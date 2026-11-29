package mx.edu.vacunas.server;

import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.parser.PacienteFileParser;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.server.repository.PacienteRepository;
import mx.edu.vacunas.server.service.ParallelOperationEngine;
import mx.edu.vacunas.server.service.ParallelOperationEngine.EngineResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParallelOperationEngineTest {

    private static Path resolveSeedFile() {
        Path direct = Path.of("src/test/resources/pacientes-seed.txt");
        if (Files.exists(direct)) {
            return direct;
        }
        Path fromRoot = Path.of("server/src/test/resources/pacientes-seed.txt");
        if (Files.exists(fromRoot)) {
            return fromRoot;
        }
        throw new IllegalStateException("No se encontró pacientes-seed.txt");
    }

    @Test
    void executesAllDirectoryQueriesAndFlexibleAgendaCorrectly(@TempDir Path tempDir) throws IOException {
        Path copy = tempDir.resolve("pacientes.txt");
        Files.copy(resolveSeedFile(), copy);

        PacienteRepository repo = new PacienteRepository(copy);
        assertEquals(3, repo.findIndexByNormalizedKey("gael razo montanez"));

        try (ParallelOperationEngine engine = new ParallelOperationEngine(repo, 8, 4)) {
            LocalDate workDate = FechaParser.parse("15/10/2026");

            // Directorio solo nombres: siempre sin comas
            EngineResult<PatientNamesResponse> names = engine.listPatientNames();
            assertEquals(15, names.data().totalPatients());
            assertEquals("Alma Sofia Torres", names.data().names().getFirst());
            assertEquals("Oscar Garcia Vera", names.data().names().getLast());
            assertTrue(names.data().names().stream().noneMatch(n -> n.contains(",")));
            assertTrue(names.workerThreads().size() >= 2);

            // Directorio completo paginado de 5 en 5
            EngineResult<PaginatedPatientsResponse> page1 = engine.listPatientsPaginated(1, 5);
            assertEquals(15, page1.data().totalPatients());
            assertEquals(3, page1.data().totalPages());
            assertEquals(5, page1.data().items().size());
            assertEquals("Alma Sofia Torres", page1.data().items().getFirst().nombreVisible());
            assertTrue(page1.workerThreads().size() >= 2);

            // Detalle consultando sin comas ni importar acento
            EngineResult<PatientDetailResponse> detail = engine.getPatientDetail("Gael Razo Montañez", workDate);
            assertEquals("Gael Razo Montanez", detail.data().paciente().nombreVisible());
            assertEquals(2, detail.data().edad());
            assertEquals(3, detail.data().paciente().aplicadas().size());
            assertTrue(detail.workerThreads().size() >= 2);

            // Intervalo de edades (4..6 años al 15/10/2026)
            EngineResult<AgeRangeResponse> ageRange = engine.findByAgeRange(4, 6, workDate);
            assertTrue(ageRange.workerThreads().size() >= 2);
            assertTrue(ageRange.data().items().stream().allMatch(x -> x.edad() >= 4 && x.edad() <= 6));
            assertTrue(ageRange.data().items().stream().anyMatch(x -> x.paciente().nombre().equals("Camila Fernandez Ruiz")));

            // Agenda flexible 1: combinada vacuna + próximos 7 días
            EngineResult<UpcomingNext7DaysResponse> next7 = engine.upcomingVaccineNext7Days(
                    "hepatitis A", FechaParser.parse("14/10/2026"));
            assertEquals(1, next7.data().totalMatched());
            assertEquals("Gabriela Hernandez Cruz", next7.data().items().getFirst().nombre());
            assertTrue(next7.workerThreads().size() >= 2);

            // Agenda flexible 2: SOLO por fecha (próximos 7 días desde 14/10/2026, sin filtro de paciente ni vacuna)
            EngineResult<UpcomingNext7DaysResponse> byDateOnly = engine.upcomingVaccineNext7Days(
                    new UpcomingNext7DaysRequest(null, null, "14/10/2026", AgendaDateMode.NEXT_7_DAYS));
            assertEquals(List.of("Gabriela Hernandez Cruz", "Isabela Navarro Reyes"),
                    byDateOnly.data().items().stream().map(MonthlyPatientEntryDto::nombre).toList());
            assertTrue(byDateOnly.workerThreads().size() >= 2);

            // Agenda flexible 3: SOLO por fecha exacta
            EngineResult<UpcomingNext7DaysResponse> byExactDate = engine.upcomingVaccineNext7Days(
                    new UpcomingNext7DaysRequest(null, null, "14/10/2026", AgendaDateMode.EXACT_DATE));
            assertEquals(1, byExactDate.data().totalMatched());
            assertEquals("Isabela Navarro Reyes", byExactDate.data().items().getFirst().nombre());
            assertTrue(byExactDate.workerThreads().size() >= 2);

            // Agenda flexible 4: SOLO por nombre de paciente (sin comas ni acentos, ANY_DATE)
            EngineResult<UpcomingNext7DaysResponse> byPatientOnly = engine.upcomingVaccineNext7Days(
                    new UpcomingNext7DaysRequest("gael montañez", null, null, AgendaDateMode.ANY_DATE));
            assertEquals(1, byPatientOnly.data().totalMatched());
            assertEquals("Gael Razo Montanez", byPatientOnly.data().items().getFirst().nombre());
            assertEquals("hepatitis b", byPatientOnly.data().items().getFirst().vacunas().getFirst().nombre());
            assertTrue(byPatientOnly.workerThreads().size() >= 2);

            // Agenda flexible 5: SOLO por vacuna (ANY_DATE)
            EngineResult<UpcomingNext7DaysResponse> byVaccineOnly = engine.upcomingVaccineNext7Days(
                    new UpcomingNext7DaysRequest(null, "hepatitis A", null, AgendaDateMode.ANY_DATE));
            assertEquals(List.of("Camila Fernandez Ruiz", "Gabriela Hernandez Cruz"),
                    byVaccineOnly.data().items().stream().map(MonthlyPatientEntryDto::nombre).toList());
            assertTrue(byVaccineOnly.workerThreads().size() >= 2);

            // Agenda flexible 6: rechaza cuando los 3 criterios están vacíos
            assertThrows(IllegalArgumentException.class, () -> engine.upcomingVaccineNext7Days(
                    new UpcomingNext7DaysRequest(null, null, null, AgendaDateMode.ANY_DATE)));

            // Aplicadas en el mes actual (15/10/2026) -> nombres visibles sin comas
            EngineResult<MonthlyVaccinesResponse> currentMonth = engine.appliedVaccinesCurrentMonth(workDate);
            assertEquals(4, currentMonth.data().totalMatched());
            assertEquals(List.of(
                    "Camila Fernandez Ruiz",
                    "Emilia Vargas Soto",
                    "Gael Razo Montanez",
                    "Isabela Navarro Reyes"
            ), currentMonth.data().items().stream().map(MonthlyPatientEntryDto::nombre).toList());
            assertTrue(currentMonth.workerThreads().size() >= 2);

            // Estadística última semana (08/10/2026 -> 01/10..08/10)
            EngineResult<AppliedLastWeekStatsResponse> lastWeek = engine.statsAppliedLastWeek(FechaParser.parse("08/10/2026"));
            assertEquals(6, lastWeek.data().totalVaccinesApplied());
            assertEquals(4, lastWeek.data().totalPatients());
            assertTrue(lastWeek.workerThreads().size() >= 2);

            // Estadística vacuna próxima siguiente mes (15/11/2026 -> 12/2026 influenza = 2)
            EngineResult<NextMonthVaccineStatsResponse> nextMonth = engine.statsUpcomingVaccineNextMonth(
                    "influenza", FechaParser.parse("15/11/2026"));
            assertEquals(12, nextMonth.data().targetMonth());
            assertEquals(2026, nextMonth.data().targetYear());
            assertEquals(2, nextMonth.data().totalDosesScheduled());
            assertEquals(2, nextMonth.data().totalPatients());
            assertTrue(nextMonth.workerThreads().size() >= 2);

            // Búsqueda por nombre sin comas ni orden estricto y por fecha de nacimiento
            EngineResult<SearchResponse> searchByTokens = engine.searchPatients("montañez gael", SearchCriteria.NAME);
            assertEquals(1, searchByTokens.data().totalMatched());
            assertEquals("Gael Razo Montanez", searchByTokens.data().items().getFirst().nombreVisible());

            EngineResult<SearchResponse> searchByBirth = engine.searchPatients("29/06/2020", SearchCriteria.BIRTH_DATE);
            assertEquals(1, searchByBirth.data().totalMatched());
            assertEquals("Emilia Vargas Soto", searchByBirth.data().items().getFirst().nombreVisible());
        }
    }

    @Test
    void preservesFileOrderAndStorageCommasOnUpdatesAndAppendsNewPatientsAtEnd(@TempDir Path tempDir) throws IOException {
        Path copy = tempDir.resolve("pacientes.txt");
        Files.copy(resolveSeedFile(), copy);

        PacienteRepository repo = new PacienteRepository(copy);
        try (ParallelOperationEngine engine = new ParallelOperationEngine(repo, 8, 4)) {
            // Registrar nuevo paciente -> se guarda con comas en almacén al final del archivo
            EngineResult<AddPatientResponse> addPatient = engine.addPatient(new AddPatientRequest(
                    NombreFormato.toStorageName("Zoe", "Perez", "Luna"),
                    "29/02/2024",
                    List.of(new VacunaDto("bcg", "01/03/2024")),
                    List.of(new VacunaDto("hexavalente", "29/04/2024"))
            ));
            assertEquals("WRITE", addPatient.lockMode());
            assertEquals(16, addPatient.data().totalPatients());
            assertTrue(addPatient.workerThreads().size() >= 2);

            // Modificar paciente existente en posición 5 (Alma Sofia Torres) -> debe conservar índice 5
            EngineResult<UpdatePatientResponse> updated = engine.updatePatient(new UpdatePatientRequest(
                    "Alma Sofia Torres",
                    "Alma Sofia Torres Vega",
                    "09/01/2021"
            ));
            assertEquals("Alma Sofia Torres Vega", updated.data().paciente().nombreVisible());
            assertTrue(updated.workerThreads().size() >= 2);

            // Registrar vacuna en paciente existente usando nombre sin comas -> conserva comas en almacén
            EngineResult<RegisterVaccineResponse> gaelApplied = engine.registerAppliedVaccine(new RegisterVaccineRequest(
                    "Gael Razo Montañez", "Hepatitis B", "23/02/2027", true));
            assertTrue(gaelApplied.data().removedFromUpcoming());
            assertEquals("Gael, Razo, Montanez", gaelApplied.data().paciente().nombre());

            // Registrar aplicación y agregar próxima en el paciente nuevo buscando sin comas
            EngineResult<RegisterVaccineResponse> applied = engine.registerAppliedVaccine(new RegisterVaccineRequest(
                    "Zoe Perez Luna", "hexavalente", "30/04/2024", true));
            assertTrue(applied.data().removedFromUpcoming());
            assertEquals(2, applied.data().paciente().aplicadas().size());
            assertTrue(applied.data().paciente().proximas().isEmpty());

            EngineResult<RegisterVaccineResponse> upcoming = engine.addUpcomingVaccine(new RegisterVaccineRequest(
                    "Zoe Perez Luna", "influenza", "15/11/2026", false));
            assertEquals(1, upcoming.data().paciente().proximas().size());

            // Modificar y luego eliminar esa vacuna próxima
            EngineResult<ModifyVaccineResponse> modVac = engine.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                    "Zoe Perez Luna", TipoVacuna.PROXIMA, 0, VaccineAction.UPDATE, "influenza tetravalente", "20/11/2026"));
            assertEquals("influenza tetravalente", modVac.data().paciente().proximas().getFirst().nombre());

            EngineResult<ModifyVaccineResponse> delVac = engine.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                    "Zoe Perez Luna", TipoVacuna.PROXIMA, 0, VaccineAction.DELETE, null, null));
            assertTrue(delVac.data().paciente().proximas().isEmpty());

            // Eliminar paciente existente
            EngineResult<DeletePatientResponse> deleted = engine.deletePatient("Julian Ortega Mendez");
            assertEquals(15, deleted.data().totalPatients());
        }

        // Recargar archivo de disco y validar orden + comas en almacén + nuevo índice O(1)
        var reloaded = PacienteFileParser.parseFile(copy);
        assertTrue(reloaded.warnings().isEmpty());
        assertEquals(15, reloaded.pacientes().size());
        assertEquals("Nieves, Casco, Ramirez", reloaded.pacientes().get(0).nombre());
        assertEquals("Gael, Razo, Montanez", reloaded.pacientes().get(3).nombre());
        assertEquals("Alma Sofia Torres Vega", reloaded.pacientes().get(5).nombre());
        assertEquals("Zoe, Perez, Luna", reloaded.pacientes().getLast().nombre());

        PacienteRepository reloadedRepo = new PacienteRepository(copy);
        assertEquals(3, reloadedRepo.findIndexByNormalizedKey("gael razo montanez"));
        assertEquals(14, reloadedRepo.findIndexByNormalizedKey("zoe perez luna"));
    }
}
