package mx.edu.vacunas.server.service;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.model.Vacuna;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.PacienteFileSerializer;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.server.metrics.ServerMetrics;
import mx.edu.vacunas.server.repository.PacienteRepository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Motor de procesamiento multihilo interno para las 14 operaciones clínicas, búsqueda y salud.
 * Mantiene carriles dedicados de hilos trabajadores (worker-pool-1..N) con despacho round-robin
 * garantizando >= 2 hilos internos simultáneos por operación sin riesgo de deadlock.
 */
public final class ParallelOperationEngine implements AutoCloseable {

    public record EngineResult<T>(
            T data,
            List<String> workerThreads,
            String lockMode,
            int partitions) {
    }

    private record ChunkSlice(int startInclusive, int endExclusive) {
    }

    private record TaskOutcome<R>(R result, String threadLabel) {
    }

    private record MonthlyCandidate(Paciente paciente, MonthlyPatientEntryDto entry) {
    }

    private record AgeRangeCandidate(Paciente paciente, PatientWithAgeDto entry) {
    }

    private record MergeCursor<E>(E item, int chunkIndex, int itemIndex) {
    }

    private final PacienteRepository repository;
    private final List<ExecutorService> workerLanes;
    private final int poolSize;
    private final int configuredPartitions;
    private final AtomicInteger laneCursor = new AtomicInteger(0);

    public ParallelOperationEngine(PacienteRepository repository, int requestedWorkers, int configuredPartitions) {
        this.repository = Objects.requireNonNull(repository);
        this.poolSize = Math.max(8, requestedWorkers);
        this.configuredPartitions = Math.max(2, configuredPartitions);

        List<ExecutorService> lanes = new ArrayList<>(poolSize);
        for (int i = 1; i <= poolSize; i++) {
            final int workerIndex = i;
            ThreadPoolExecutor singleWorker = new ThreadPoolExecutor(
                    1,
                    1,
                    0L,
                    TimeUnit.MILLISECONDS,
                    new LinkedBlockingQueue<>(),
                    runnable -> {
                        Thread t = new Thread(runnable, "worker-pool-" + workerIndex);
                        t.setDaemon(false);
                        return t;
                    });
            singleWorker.prestartAllCoreThreads();
            lanes.add(singleWorker);
        }
        this.workerLanes = List.copyOf(lanes);
    }

    public int workerPoolSize() {
        return poolSize;
    }

    private <R> CompletableFuture<TaskOutcome<R>> submitLeafTask(int laneOffset, Supplier<R> work) {
        int laneIndex = Math.floorMod(laneOffset, poolSize);
        ExecutorService lane = workerLanes.get(laneIndex);
        return CompletableFuture.supplyAsync(() -> new TaskOutcome<>(work.get(), currentThreadLabel()), lane);
    }

    // 1. Directorio: Listado alfabético de solo nombres
    public EngineResult<PatientNamesResponse> listPatientNames() {
        Comparator<String> nameComparator = String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<String>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<String> names = new ArrayList<>(slice.endExclusive() - slice.startInclusive());
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        names.add(snapshot.get(i).nombre());
                    }
                    names.sort(nameComparator);
                    return names;
                }));
            }

            List<TaskOutcome<List<String>>> outcomes = awaitAll(futures);
            List<String> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    nameComparator);
            return new EngineResult<>(
                    new PatientNamesResponse(merged.size(), merged),
                    collectDistinctThreads(outcomes),
                    "READ",
                    slices.size());
        });
    }

    // 2. Directorio: Listado alfabético completo paginado de 5 en 5
    public EngineResult<PaginatedPatientsResponse> listPatientsPaginated(int page, int pageSize) {
        int safePageSize = pageSize < 1 ? PaginatedPatientsRequest.DEFAULT_PAGE_SIZE : pageSize;
        int safePage = Math.max(1, page);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<Paciente>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<Paciente> sortedChunk = new ArrayList<>(
                            snapshot.subList(slice.startInclusive(), slice.endExclusive()));
                    sortedChunk.sort(Paciente.ALPHABETICAL_COMPARATOR);
                    return sortedChunk;
                }));
            }

            List<TaskOutcome<List<Paciente>>> outcomes = awaitAll(futures);
            List<Paciente> sortedAll = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Paciente.ALPHABETICAL_COMPARATOR);

            PaginatedPatientsResponse response = paginate(sortedAll, safePage, safePageSize);
            return new EngineResult<>(response, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // 3. Directorio: Consulta detallada de un paciente específico
    public EngineResult<PatientDetailResponse> getPatientDetail(String nombre, LocalDate workDate) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente es obligatorio");
        }
        LocalDate refDate = workDate != null ? workDate : LocalDate.now();
        String targetKey = nombre.trim().toLowerCase(Locale.ROOT);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Paciente>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        if (p.claveOrden().equals(targetKey)) {
                            return p;
                        }
                    }
                    return null;
                }));
            }

            List<TaskOutcome<Paciente>> outcomes = awaitAll(futures);
            Paciente found = outcomes.stream()
                    .map(TaskOutcome::result)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No se encontró el paciente: " + nombre.trim()));

            PatientDetailResponse resp = new PatientDetailResponse(
                    PacienteDto.fromModel(found),
                    found.calcularEdad(refDate));
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // 4. Gestión de Pacientes: Registrar nuevo paciente (agregado al final de pacientes.txt)
    public EngineResult<AddPatientResponse> addPatient(AddPatientRequest request) {
        Objects.requireNonNull(request, "Datos de paciente requeridos");
        PacienteFileSerializer.validatePatientName(request.nombre());
        LocalDate nacimiento = FechaParser.parse(request.fechaNacimiento());
        List<Vacuna> aplicadas = parseDtoVaccines(request.aplicadas());
        List<Vacuna> proximas = parseDtoVaccines(request.proximas());
        Paciente nuevo = new Paciente(request.nombre().trim(), nacimiento, aplicadas, proximas);
        String targetKey = nuevo.claveOrden();

        return repository.executeWrite(workingList -> {
            List<ChunkSlice> slices = buildSlices(workingList.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Boolean>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        if (workingList.get(i).claveOrden().equals(targetKey)) {
                            return true;
                        }
                    }
                    return false;
                }));
            }

            List<TaskOutcome<Boolean>> outcomes = awaitAll(futures);
            if (outcomes.stream().anyMatch(TaskOutcome::result)) {
                throw new IllegalArgumentException("Ya existe un paciente registrado con el nombre: " + nuevo.nombre());
            }

            workingList.add(nuevo);
            AddPatientResponse resp = new AddPatientResponse(PacienteDto.fromModel(nuevo), workingList.size(), true);
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "WRITE", slices.size());
        });
    }

    // 5. Gestión de Pacientes: Modificar nombre o fecha de nacimiento (conserva posición original)
    public EngineResult<UpdatePatientResponse> updatePatient(UpdatePatientRequest request) {
        Objects.requireNonNull(request, "Datos de actualización requeridos");
        if (request.originalName() == null || request.originalName().isBlank()) {
            throw new IllegalArgumentException("El nombre original del paciente es obligatorio");
        }
        PacienteFileSerializer.validatePatientName(request.newName());
        LocalDate newBirth = FechaParser.parse(request.newBirthDate());
        String origKey = request.originalName().trim().toLowerCase(Locale.ROOT);
        String newNameTrimmed = request.newName().trim();
        String newKey = newNameTrimmed.toLowerCase(Locale.ROOT);

        return repository.executeWrite(workingList -> {
            List<ChunkSlice> slices = buildSlices(workingList.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<int[]>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    int foundIdx = -1;
                    int collisionIdx = -1;
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        String key = workingList.get(i).claveOrden();
                        if (foundIdx < 0 && key.equals(origKey)) {
                            foundIdx = i;
                        } else if (key.equals(newKey)) {
                            collisionIdx = i;
                        }
                    }
                    return new int[]{foundIdx, collisionIdx};
                }));
            }

            List<TaskOutcome<int[]>> outcomes = awaitAll(futures);
            int targetIndex = -1;
            int collisionIndex = -1;
            for (TaskOutcome<int[]> out : outcomes) {
                if (targetIndex < 0 && out.result()[0] >= 0) {
                    targetIndex = out.result()[0];
                }
                if (out.result()[1] >= 0) {
                    collisionIndex = out.result()[1];
                }
            }

            if (targetIndex < 0) {
                throw new IllegalArgumentException("No se encontró el paciente: " + request.originalName().trim());
            }
            if (collisionIndex >= 0 && collisionIndex != targetIndex) {
                throw new IllegalArgumentException("Ya existe otro paciente con el nombre: " + newNameTrimmed);
            }

            Paciente current = workingList.get(targetIndex);
            Paciente updated = new Paciente(newNameTrimmed, newBirth, current.aplicadas(), current.proximas());
            workingList.set(targetIndex, updated);

            return new EngineResult<>(
                    new UpdatePatientResponse(PacienteDto.fromModel(updated), true),
                    collectDistinctThreads(outcomes),
                    "WRITE",
                    slices.size());
        });
    }

    // 6. Gestión de Pacientes: Eliminar un paciente (conserva orden relativo de los demás)
    public EngineResult<DeletePatientResponse> deletePatient(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente a eliminar es obligatorio");
        }
        String targetKey = nombre.trim().toLowerCase(Locale.ROOT);

        return repository.executeWrite(workingList -> {
            List<ChunkSlice> slices = buildSlices(workingList.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Integer>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> findPatientIndexInSlice(workingList, slice, targetKey)));
            }

            List<TaskOutcome<Integer>> outcomes = awaitAll(futures);
            int targetIndex = outcomes.stream()
                    .map(TaskOutcome::result)
                    .filter(idx -> idx >= 0)
                    .findFirst()
                    .orElse(-1);

            if (targetIndex < 0) {
                throw new IllegalArgumentException("No se encontró el paciente: " + nombre.trim());
            }

            Paciente removed = workingList.remove(targetIndex);
            DeletePatientResponse resp = new DeletePatientResponse(
                    PacienteDto.fromModel(removed),
                    workingList.size(),
                    true);
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "WRITE", slices.size());
        });
    }

    // 7. Gestión de Vacunas: Registrar aplicación de vacuna (conserva posición original)
    public EngineResult<RegisterVaccineResponse> registerAppliedVaccine(RegisterVaccineRequest request) {
        return appendVaccineToPatient(request, TipoVacuna.APLICADA);
    }

    // 8. Gestión de Vacunas: Agregar vacuna próxima (conserva posición original)
    public EngineResult<RegisterVaccineResponse> addUpcomingVaccine(RegisterVaccineRequest request) {
        return appendVaccineToPatient(request, TipoVacuna.PROXIMA);
    }

    private EngineResult<RegisterVaccineResponse> appendVaccineToPatient(
            RegisterVaccineRequest request,
            TipoVacuna tipo) {
        Objects.requireNonNull(request, "Datos de vacuna requeridos");
        if (request.nombrePaciente() == null || request.nombrePaciente().isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente es obligatorio");
        }
        PacienteFileSerializer.validateVaccineName(request.nombreVacuna());
        LocalDate fecha = FechaParser.parse(request.fechaVacuna());
        Vacuna nuevaVacuna = new Vacuna(request.nombreVacuna().trim(), fecha);
        String targetKey = request.nombrePaciente().trim().toLowerCase(Locale.ROOT);

        return repository.executeWrite(workingList -> {
            List<ChunkSlice> slices = buildSlices(workingList.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Integer>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> findPatientIndexInSlice(workingList, slice, targetKey)));
            }

            List<TaskOutcome<Integer>> outcomes = awaitAll(futures);
            int targetIndex = outcomes.stream()
                    .map(TaskOutcome::result)
                    .filter(idx -> idx >= 0)
                    .findFirst()
                    .orElse(-1);

            if (targetIndex < 0) {
                throw new IllegalArgumentException("No se encontró el paciente: " + request.nombrePaciente().trim());
            }

            Paciente current = workingList.get(targetIndex);
            List<Vacuna> aplicadas = new ArrayList<>(current.aplicadas());
            List<Vacuna> proximas = new ArrayList<>(current.proximas());
            boolean removedFromUpcoming = false;

            if (tipo == TipoVacuna.APLICADA) {
                aplicadas.add(nuevaVacuna);
                if (request.removeMatchingUpcoming()) {
                    String vacNeedle = nuevaVacuna.nombre().toLowerCase(Locale.ROOT);
                    for (int i = 0; i < proximas.size(); i++) {
                        if (proximas.get(i).nombre().toLowerCase(Locale.ROOT).equals(vacNeedle)) {
                            proximas.remove(i);
                            removedFromUpcoming = true;
                            break;
                        }
                    }
                }
            } else {
                proximas.add(nuevaVacuna);
            }

            Paciente updated = new Paciente(current.nombre(), current.fechaNacimiento(), aplicadas, proximas);
            workingList.set(targetIndex, updated);

            return new EngineResult<>(
                    new RegisterVaccineResponse(PacienteDto.fromModel(updated), removedFromUpcoming, true),
                    collectDistinctThreads(outcomes),
                    "WRITE",
                    slices.size());
        });
    }

    // 9. Gestión de Vacunas: Modificar o eliminar vacuna existente (conserva posición original)
    public EngineResult<ModifyVaccineResponse> modifyOrDeleteVaccine(ModifyVaccineRequest request) {
        Objects.requireNonNull(request, "Datos de edición requeridos");
        if (request.nombrePaciente() == null || request.nombrePaciente().isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente es obligatorio");
        }
        TipoVacuna tipo = Objects.requireNonNull(request.tipo(), "El tipo de vacuna (APLICADA/PROXIMA) es obligatorio");
        VaccineAction action = Objects.requireNonNull(request.action(), "La acción (UPDATE/DELETE) es obligatoria");

        Vacuna editedVaccine = null;
        if (action == VaccineAction.UPDATE) {
            PacienteFileSerializer.validateVaccineName(request.nuevoNombreVacuna());
            LocalDate nuevaFecha = FechaParser.parse(request.nuevaFechaVacuna());
            editedVaccine = new Vacuna(request.nuevoNombreVacuna().trim(), nuevaFecha);
        }

        final Vacuna finalEdited = editedVaccine;
        String targetKey = request.nombrePaciente().trim().toLowerCase(Locale.ROOT);

        return repository.executeWrite(workingList -> {
            List<ChunkSlice> slices = buildSlices(workingList.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Integer>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> findPatientIndexInSlice(workingList, slice, targetKey)));
            }

            List<TaskOutcome<Integer>> outcomes = awaitAll(futures);
            int targetIndex = outcomes.stream()
                    .map(TaskOutcome::result)
                    .filter(idx -> idx >= 0)
                    .findFirst()
                    .orElse(-1);

            if (targetIndex < 0) {
                throw new IllegalArgumentException("No se encontró el paciente: " + request.nombrePaciente().trim());
            }

            Paciente current = workingList.get(targetIndex);
            List<Vacuna> aplicadas = new ArrayList<>(current.aplicadas());
            List<Vacuna> proximas = new ArrayList<>(current.proximas());
            List<Vacuna> targetList = (tipo == TipoVacuna.APLICADA) ? aplicadas : proximas;

            int vIdx = request.vaccineIndex();
            if (vIdx < 0 || vIdx >= targetList.size()) {
                throw new IllegalArgumentException(
                        "Índice de vacuna fuera de rango (" + vIdx + ") para lista de tamaño " + targetList.size());
            }

            if (action == VaccineAction.UPDATE) {
                targetList.set(vIdx, finalEdited);
            } else {
                targetList.remove(vIdx);
            }

            Paciente updated = new Paciente(current.nombre(), current.fechaNacimiento(), aplicadas, proximas);
            workingList.set(targetIndex, updated);

            return new EngineResult<>(
                    new ModifyVaccineResponse(PacienteDto.fromModel(updated), action, true),
                    collectDistinctThreads(outcomes),
                    "WRITE",
                    slices.size());
        });
    }

    // 10. Consultas y Agenda: Buscar pacientes por intervalo de edades
    public EngineResult<AgeRangeResponse> findByAgeRange(int minAge, int maxAge, LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        if (minAge < 0 || maxAge < minAge) {
            throw new IllegalArgumentException("Rango de edades inválido (debe cumplir 0 <= mínima <= máxima)");
        }
        String formattedDate = FechaParser.format(workDate);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<AgeRangeCandidate>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<AgeRangeCandidate> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        if (!workDate.isBefore(p.fechaNacimiento())) {
                            int edad = p.calcularEdad(workDate);
                            if (edad >= minAge && edad <= maxAge) {
                                local.add(new AgeRangeCandidate(p, new PatientWithAgeDto(PacienteDto.fromModel(p), edad)));
                            }
                        }
                    }
                    local.sort(Comparator.comparing(AgeRangeCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
                    return local;
                }));
            }

            List<TaskOutcome<List<AgeRangeCandidate>>> outcomes = awaitAll(futures);
            List<AgeRangeCandidate> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Comparator.comparing(AgeRangeCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));

            List<PatientWithAgeDto> items = merged.stream().map(AgeRangeCandidate::entry).toList();
            return new EngineResult<>(
                    new AgeRangeResponse(minAge, maxAge, formattedDate, items.size(), items),
                    collectDistinctThreads(outcomes),
                    "READ",
                    slices.size());
        });
    }

    // 11. Consultas y Agenda: Pacientes con una vacuna próxima en los siguientes 7 días (orden alfabético)
    public EngineResult<UpcomingNext7DaysResponse> upcomingVaccineNext7Days(String vaccineName, LocalDate workDate) {
        if (vaccineName == null || vaccineName.isBlank()) {
            throw new IllegalArgumentException("El nombre de la vacuna es obligatorio");
        }
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        String trimmed = vaccineName.trim();
        String needle = trimmed.toLowerCase(Locale.ROOT);
        LocalDate endDate = workDate.plusDays(7);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<MonthlyCandidate>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<MonthlyCandidate> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        List<VacunaDto> matched = p.proximas().stream()
                                .filter(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle)
                                        && !v.fecha().isBefore(workDate)
                                        && !v.fecha().isAfter(endDate))
                                .map(VacunaDto::fromModel)
                                .toList();
                        if (!matched.isEmpty()) {
                            local.add(new MonthlyCandidate(
                                    p,
                                    new MonthlyPatientEntryDto(p.nombre(), p.calcularEdad(workDate), matched)));
                        }
                    }
                    local.sort(Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
                    return local;
                }));
            }

            List<TaskOutcome<List<MonthlyCandidate>>> outcomes = awaitAll(futures);
            List<MonthlyCandidate> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
            List<MonthlyPatientEntryDto> items = merged.stream().map(MonthlyCandidate::entry).toList();

            UpcomingNext7DaysResponse resp = new UpcomingNext7DaysResponse(
                    trimmed,
                    FechaParser.format(workDate),
                    FechaParser.format(endDate),
                    items.size(),
                    items);
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // 12. Consultas y Agenda: Pacientes con vacunas aplicadas en el mes actual (orden alfabético)
    public EngineResult<MonthlyVaccinesResponse> appliedVaccinesCurrentMonth(LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        int month = workDate.getMonthValue();
        int year = workDate.getYear();
        String formattedDate = FechaParser.format(workDate);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<MonthlyCandidate>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<MonthlyCandidate> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        List<VacunaDto> matched = p.aplicadas().stream()
                                .filter(v -> v.fecha().getMonthValue() == month && v.fecha().getYear() == year)
                                .map(VacunaDto::fromModel)
                                .toList();
                        if (!matched.isEmpty()) {
                            local.add(new MonthlyCandidate(
                                    p,
                                    new MonthlyPatientEntryDto(p.nombre(), p.calcularEdad(workDate), matched)));
                        }
                    }
                    local.sort(Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
                    return local;
                }));
            }

            List<TaskOutcome<List<MonthlyCandidate>>> outcomes = awaitAll(futures);
            List<MonthlyCandidate> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
            List<MonthlyPatientEntryDto> items = merged.stream().map(MonthlyCandidate::entry).toList();

            MonthlyVaccinesResponse response = new MonthlyVaccinesResponse(formattedDate, month, year, items.size(), items);
            return new EngineResult<>(response, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // 13. Estadísticas: Número total de vacunas aplicadas en la última semana
    public EngineResult<AppliedLastWeekStatsResponse> statsAppliedLastWeek(LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        LocalDate fromDate = workDate.minusDays(7);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<MonthlyCandidate>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<MonthlyCandidate> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        List<VacunaDto> matched = p.aplicadas().stream()
                                .filter(v -> !v.fecha().isBefore(fromDate) && !v.fecha().isAfter(workDate))
                                .map(VacunaDto::fromModel)
                                .toList();
                        if (!matched.isEmpty()) {
                            local.add(new MonthlyCandidate(
                                    p,
                                    new MonthlyPatientEntryDto(p.nombre(), p.calcularEdad(workDate), matched)));
                        }
                    }
                    local.sort(Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
                    return local;
                }));
            }

            List<TaskOutcome<List<MonthlyCandidate>>> outcomes = awaitAll(futures);
            List<MonthlyCandidate> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
            List<MonthlyPatientEntryDto> breakdown = merged.stream().map(MonthlyCandidate::entry).toList();
            int totalApplied = breakdown.stream().mapToInt(e -> e.vacunas().size()).sum();

            AppliedLastWeekStatsResponse resp = new AppliedLastWeekStatsResponse(
                    FechaParser.format(fromDate),
                    FechaParser.format(workDate),
                    totalApplied,
                    breakdown.size(),
                    breakdown);
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // 14. Estadísticas: Total de una determinada vacuna próxima a aplicarse en el siguiente mes
    public EngineResult<NextMonthVaccineStatsResponse> statsUpcomingVaccineNextMonth(
            String vaccineName,
            LocalDate workDate) {
        if (vaccineName == null || vaccineName.isBlank()) {
            throw new IllegalArgumentException("El nombre de la vacuna es obligatorio");
        }
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        String trimmed = vaccineName.trim();
        String needle = trimmed.toLowerCase(Locale.ROOT);
        YearMonth nextMonth = YearMonth.from(workDate).plusMonths(1);
        int targetMonth = nextMonth.getMonthValue();
        int targetYear = nextMonth.getYear();

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<MonthlyCandidate>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<MonthlyCandidate> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        List<VacunaDto> matched = p.proximas().stream()
                                .filter(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle)
                                        && v.fecha().getMonthValue() == targetMonth
                                        && v.fecha().getYear() == targetYear)
                                .map(VacunaDto::fromModel)
                                .toList();
                        if (!matched.isEmpty()) {
                            local.add(new MonthlyCandidate(
                                    p,
                                    new MonthlyPatientEntryDto(p.nombre(), p.calcularEdad(workDate), matched)));
                        }
                    }
                    local.sort(Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
                    return local;
                }));
            }

            List<TaskOutcome<List<MonthlyCandidate>>> outcomes = awaitAll(futures);
            List<MonthlyCandidate> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Comparator.comparing(MonthlyCandidate::paciente, Paciente.ALPHABETICAL_COMPARATOR));
            List<MonthlyPatientEntryDto> breakdown = merged.stream().map(MonthlyCandidate::entry).toList();
            int totalDoses = breakdown.stream().mapToInt(e -> e.vacunas().size()).sum();

            NextMonthVaccineStatsResponse resp = new NextMonthVaccineStatsResponse(
                    trimmed,
                    targetMonth,
                    targetYear,
                    totalDoses,
                    breakdown.size(),
                    breakdown);
            return new EngineResult<>(resp, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    // Soporte: Búsqueda por nombre, fecha de nacimiento, vacuna o todo
    public EngineResult<SearchResponse> searchPatients(String rawQuery, SearchCriteria criteria) {
        if (rawQuery == null || rawQuery.isBlank()) {
            throw new IllegalArgumentException("El texto de búsqueda no puede estar vacío");
        }
        SearchCriteria effectiveCriteria = criteria != null ? criteria : SearchCriteria.ALL;
        String trimmed = rawQuery.trim();
        String needle = trimmed.toLowerCase(Locale.ROOT);

        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<List<Paciente>>>> futures = new ArrayList<>(slices.size());

            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> {
                    List<Paciente> local = new ArrayList<>();
                    for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
                        Paciente p = snapshot.get(i);
                        boolean matches = switch (effectiveCriteria) {
                            case NAME -> p.claveOrden().contains(needle);
                            case BIRTH_DATE -> FechaParser.format(p.fechaNacimiento()).contains(trimmed);
                            case VACCINE ->
                                    p.aplicadas().stream().anyMatch(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle))
                                            || p.proximas().stream().anyMatch(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle));
                            case ALL -> p.claveOrden().contains(needle)
                                    || FechaParser.format(p.fechaNacimiento()).contains(trimmed)
                                    || p.aplicadas().stream().anyMatch(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle))
                                    || p.proximas().stream().anyMatch(v -> v.nombre().toLowerCase(Locale.ROOT).contains(needle));
                        };
                        if (matches) {
                            local.add(p);
                        }
                    }
                    local.sort(Paciente.ALPHABETICAL_COMPARATOR);
                    return local;
                }));
            }

            List<TaskOutcome<List<Paciente>>> outcomes = awaitAll(futures);
            List<Paciente> merged = kWayMerge(
                    outcomes.stream().map(TaskOutcome::result).toList(),
                    Paciente.ALPHABETICAL_COMPARATOR);
            List<PacienteDto> dtos = merged.stream().map(PacienteDto::fromModel).toList();

            return new EngineResult<>(
                    new SearchResponse(trimmed, effectiveCriteria, dtos.size(), dtos),
                    collectDistinctThreads(outcomes),
                    "READ",
                    slices.size());
        });
    }

    // Salud del servidor (no modifica contadores)
    public EngineResult<ServerStatusResponse> pingStatus(ServerMetrics metrics, int maxClients) {
        return repository.executeRead(snapshot -> {
            List<ChunkSlice> slices = buildSlices(snapshot.size());
            int baseLane = laneCursor.getAndAdd(slices.size());
            List<CompletableFuture<TaskOutcome<Integer>>> futures = new ArrayList<>(slices.size());
            for (int idx = 0; idx < slices.size(); idx++) {
                ChunkSlice slice = slices.get(idx);
                futures.add(submitLeafTask(baseLane + idx, () -> slice.endExclusive() - slice.startInclusive()));
            }
            List<TaskOutcome<Integer>> outcomes = awaitAll(futures);
            int counted = outcomes.stream().mapToInt(TaskOutcome::result).sum();

            ServerStatusResponse status = new ServerStatusResponse(
                    "ONLINE",
                    counted,
                    metrics.activeClients(),
                    maxClients,
                    poolSize,
                    metrics.totalRequests(),
                    metrics.readRequests(),
                    metrics.writeRequests(),
                    metrics.uptimeSeconds(),
                    repository.dataFile().toString());
            return new EngineResult<>(status, collectDistinctThreads(outcomes), "READ", slices.size());
        });
    }

    private static int findPatientIndexInSlice(List<Paciente> list, ChunkSlice slice, String targetKey) {
        for (int i = slice.startInclusive(); i < slice.endExclusive(); i++) {
            if (list.get(i).claveOrden().equals(targetKey)) {
                return i;
            }
        }
        return -1;
    }

    private List<ChunkSlice> buildSlices(int totalSize) {
        if (totalSize == 0) {
            return List.of(new ChunkSlice(0, 0));
        }
        if (totalSize == 1) {
            return List.of(new ChunkSlice(0, 1));
        }
        int partitions = Math.min(Math.min(configuredPartitions, poolSize), totalSize);
        if (partitions < 2) {
            partitions = 2;
        }
        List<ChunkSlice> slices = new ArrayList<>(partitions);
        int baseSize = totalSize / partitions;
        int remainder = totalSize % partitions;
        int cursor = 0;
        for (int i = 0; i < partitions; i++) {
            int len = baseSize + (i < remainder ? 1 : 0);
            slices.add(new ChunkSlice(cursor, cursor + len));
            cursor += len;
        }
        return slices;
    }

    private static <R> List<TaskOutcome<R>> awaitAll(List<CompletableFuture<TaskOutcome<R>>> futures) {
        CompletableFuture<?>[] arr = futures.toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(arr).join();
        return futures.stream().map(CompletableFuture::join).toList();
    }

    private static <E> List<E> kWayMerge(List<List<E>> sortedChunks, Comparator<E> comparator) {
        PriorityQueue<MergeCursor<E>> pq = new PriorityQueue<>((a, b) -> {
            int cmp = comparator.compare(a.item(), b.item());
            if (cmp != 0) {
                return cmp;
            }
            int chunkCmp = Integer.compare(a.chunkIndex(), b.chunkIndex());
            return chunkCmp != 0 ? chunkCmp : Integer.compare(a.itemIndex(), b.itemIndex());
        });

        int total = 0;
        for (int c = 0; c < sortedChunks.size(); c++) {
            List<E> chunk = sortedChunks.get(c);
            total += chunk.size();
            if (!chunk.isEmpty()) {
                pq.offer(new MergeCursor<>(chunk.get(0), c, 0));
            }
        }

        List<E> merged = new ArrayList<>(total);
        while (!pq.isEmpty()) {
            MergeCursor<E> current = pq.poll();
            merged.add(current.item());
            int nextIndex = current.itemIndex() + 1;
            List<E> chunk = sortedChunks.get(current.chunkIndex());
            if (nextIndex < chunk.size()) {
                pq.offer(new MergeCursor<>(chunk.get(nextIndex), current.chunkIndex(), nextIndex));
            }
        }
        return merged;
    }

    private static PaginatedPatientsResponse paginate(List<Paciente> sortedAll, int page, int pageSize) {
        int totalPatients = sortedAll.size();
        if (totalPatients == 0) {
            return new PaginatedPatientsResponse(1, pageSize, 0, 0, List.of());
        }
        int totalPages = (int) Math.ceil((double) totalPatients / pageSize);
        int effectivePage = Math.min(Math.max(1, page), totalPages);
        int from = (effectivePage - 1) * pageSize;
        int to = Math.min(from + pageSize, totalPatients);
        List<PacienteDto> items = sortedAll.subList(from, to).stream().map(PacienteDto::fromModel).toList();
        return new PaginatedPatientsResponse(effectivePage, pageSize, totalPatients, totalPages, items);
    }

    private static List<Vacuna> parseDtoVaccines(List<VacunaDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }
        List<Vacuna> result = new ArrayList<>(dtos.size());
        for (VacunaDto dto : dtos) {
            PacienteFileSerializer.validateVaccineName(dto.nombre());
            result.add(new Vacuna(dto.nombre().trim(), FechaParser.parse(dto.fecha())));
        }
        return result;
    }

    private static <R> List<String> collectDistinctThreads(List<TaskOutcome<R>> outcomes) {
        Set<String> set = new LinkedHashSet<>();
        for (TaskOutcome<R> outcome : outcomes) {
            set.add(outcome.threadLabel());
        }
        return List.copyOf(set);
    }

    private static String currentThreadLabel() {
        Thread t = Thread.currentThread();
        return t.getName() + " (id=" + t.threadId() + ")";
    }

    @Override
    public void close() {
        for (ExecutorService lane : workerLanes) {
            lane.shutdown();
        }
        for (ExecutorService lane : workerLanes) {
            try {
                if (!lane.awaitTermination(5, TimeUnit.SECONDS)) {
                    lane.shutdownNow();
                }
            } catch (InterruptedException ex) {
                lane.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
