package mx.edu.vacunas.server;

import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.FechaParser;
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
        Path direct = Path.of("server/data/pacientes.txt");
        if (Files.exists(direct)) {
            return direct;
        }
        Path fromModule = Path.of("../server/data/pacientes.txt");
        if (Files.exists(fromModule)) {
            return fromModule;
        }
        throw new IllegalStateException("No se encontró server/data/pacientes.txt");
    }

    @Test
    void executesAllDirectoryQueriesAndStatisticsCorrectly(@TempDir Path tempDir) throws IOException {
        Path copy = tempDir.resolve("pacientes.txt");
        Files.copy(resolveSeedFile(), copy);

        PacienteRepository repo = new PacienteRepository(copy);
        try (ParallelOperationEngine engine = new ParallelOperationEngine(repo, 8, 4)) {
            LocalDate workDate = FechaParser.parse("15/10/2026");

            // 1. Solo nombres alfabéticos
            EngineResult<PatientNamesResponse> names = engine.listPatientNames();
            assertEquals(15, names.data().totalPatients());
            assertEquals("Alma Sofia Torres", names.data().names().getFirst());
            assertEquals("Oscar, Garcia, Vera", names.data().names().getLast());
            assertTrue(names.workerThreads().size() >= 2);

            // 2. Completo paginado de 5 en 5
            EngineResult<PaginatedPatientsResponse> page1 = engine.listPatientsPaginated(1, 5);
            assertEquals(15, page1.data().totalPatients());
            assertEquals(3, page1.data().totalPages());
            assertEquals(5, page1.data().items().size());
            assertEquals("Alma Sofia Torres", page1.data().items().getFirst().nombre());
            assertTrue(page1.workerThreads().size() >= 2);

            // 3. Consulta detallada de paciente específico
            EngineResult<PatientDetailResponse> detail = engine.getPatientDetail("Gael, Razo, Montanez", workDate);
            assertEquals(2, detail.data().edad());
            assertEquals(3, detail.data().paciente().aplicadas().size());
            assertTrue(detail.workerThreads().size() >= 2);

            // 10. Intervalo de edades (4..6 años al 15/10/2026)
            EngineResult<AgeRangeResponse> ageRange = engine.findByAgeRange(4, 6, workDate);
            assertTrue(ageRange.workerThreads().size() >= 2);
            assertTrue(ageRange.data().items().stream().allMatch(x -> x.edad() >= 4 && x.edad() <= 6));
            assertTrue(ageRange.data().items().stream().anyMatch(x -> x.paciente().nombre().equals("Camila Fernandez Ruiz")));

            // 11. Próxima vacuna en los próximos 7 días (14/10/2026 + 7d -> refuerzo DPT y hepatitis A)
            EngineResult<UpcomingNext7DaysResponse> next7 = engine.upcomingVaccineNext7Days(
                    "hepatitis A", FechaParser.parse("14/10/2026"));
            assertEquals(1, next7.data().totalMatched());
            assertEquals("Gabriela Hernandez Cruz", next7.data().items().getFirst().nombre());
            assertTrue(next7.workerThreads().size() >= 2);

            // 12. Aplicadas en el mes actual (15/10/2026)
            EngineResult<MonthlyVaccinesResponse> currentMonth = engine.appliedVaccinesCurrentMonth(workDate);
            assertEquals(4, currentMonth.data().totalMatched());
            assertEquals(List.of(
                    "Camila Fernandez Ruiz",
                    "Emilia Vargas Soto",
                    "Gael, Razo, Montanez",
                    "Isabela Navarro Reyes"
            ), currentMonth.data().items().stream().map(MonthlyPatientEntryDto::nombre).toList());
            assertTrue(currentMonth.workerThreads().size() >= 2);

            // 13. Estadística última semana (08/10/2026 -> 01/10..08/10)
            EngineResult<AppliedLastWeekStatsResponse> lastWeek = engine.statsAppliedLastWeek(FechaParser.parse("08/10/2026"));
            assertEquals(6, lastWeek.data().totalVaccinesApplied());
            assertEquals(4, lastWeek.data().totalPatients());
            assertTrue(lastWeek.workerThreads().size() >= 2);

            // 14. Estadística vacuna próxima siguiente mes (15/11/2026 -> 12/2026 influenza = 2)
            EngineResult<NextMonthVaccineStatsResponse> nextMonth = engine.statsUpcomingVaccineNextMonth(
                    "influenza", FechaParser.parse("15/11/2026"));
            assertEquals(12, nextMonth.data().targetMonth());
            assertEquals(2026, nextMonth.data().targetYear());
            assertEquals(2, nextMonth.data().totalDosesScheduled());
            assertEquals(2, nextMonth.data().totalPatients());
            assertTrue(nextMonth.workerThreads().size() >= 2);

            // Búsqueda por fecha de nacimiento
            EngineResult<SearchResponse> searchByBirth = engine.searchPatients("29/06/2020", SearchCriteria.BIRTH_DATE);
            assertEquals(1, searchByBirth.data().totalMatched());
            assertEquals("Emilia Vargas Soto", searchByBirth.data().items().getFirst().nombre());
        }
    }

    @Test
    void preservesFileOrderOnUpdatesAndAppendsNewPatientsAtEnd(@TempDir Path tempDir) throws IOException {
        Path copy = tempDir.resolve("pacientes.txt");
        Files.copy(resolveSeedFile(), copy);

        PacienteRepository repo = new PacienteRepository(copy);
        try (ParallelOperationEngine engine = new ParallelOperationEngine(repo, 8, 4)) {
            // Registrar nuevo paciente -> debe quedar al final del archivo (posición 15, índice base 0)
            EngineResult<AddPatientResponse> addPatient = engine.addPatient(new AddPatientRequest(
                    "Zoe, Perez, Luna",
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
            assertEquals("Alma Sofia Torres Vega", updated.data().paciente().nombre());
            assertTrue(updated.workerThreads().size() >= 2);

            // Registrar aplicación y agregar próxima en el paciente nuevo
            EngineResult<RegisterVaccineResponse> applied = engine.registerAppliedVaccine(new RegisterVaccineRequest(
                    "Zoe, Perez, Luna", "hexavalente", "30/04/2024", true));
            assertTrue(applied.data().removedFromUpcoming());
            assertEquals(2, applied.data().paciente().aplicadas().size());
            assertTrue(applied.data().paciente().proximas().isEmpty());

            EngineResult<RegisterVaccineResponse> upcoming = engine.addUpcomingVaccine(new RegisterVaccineRequest(
                    "Zoe, Perez, Luna", "influenza", "15/11/2026", false));
            assertEquals(1, upcoming.data().paciente().proximas().size());

            // Modificar y luego eliminar esa vacuna próxima
            EngineResult<ModifyVaccineResponse> modVac = engine.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                    "Zoe, Perez, Luna", TipoVacuna.PROXIMA, 0, VaccineAction.UPDATE, "influenza tetravalente", "20/11/2026"));
            assertEquals("influenza tetravalente", modVac.data().paciente().proximas().getFirst().nombre());

            EngineResult<ModifyVaccineResponse> delVac = engine.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                    "Zoe, Perez, Luna", TipoVacuna.PROXIMA, 0, VaccineAction.DELETE, null, null));
            assertTrue(delVac.data().paciente().proximas().isEmpty());

            // Eliminar paciente existente
            EngineResult<DeletePatientResponse> deleted = engine.deletePatient("Julian Ortega Mendez");
            assertEquals(15, deleted.data().totalPatients());
        }

        // Recargar archivo de disco y validar que conservó orden original (Alma en índice 5, Zoe al final)
        var reloaded = PacienteFileParser.parseFile(copy);
        assertTrue(reloaded.warnings().isEmpty());
        assertEquals(15, reloaded.pacientes().size());
        assertEquals("Nieves, Casco, Ramirez", reloaded.pacientes().get(0).nombre());
        assertEquals("Alma Sofia Torres Vega", reloaded.pacientes().get(5).nombre());
        assertEquals("Zoe, Perez, Luna", reloaded.pacientes().getLast().nombre());
    }
}
