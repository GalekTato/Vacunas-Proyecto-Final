package mx.edu.vacunas.server.service;

import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.*;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.server.metrics.ServerMetrics;
import mx.edu.vacunas.server.service.ParallelOperationEngine.EngineResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Enruta cada RequestEnvelope al motor paralelo y adjunta metadatos de concurrencia.
 * Las consultas PING_STATUS no incrementan los contadores de operaciones reales (R/W).
 */
public final class OperationDispatcher {

    private static final Logger LOG = LoggerFactory.getLogger(OperationDispatcher.class);

    private final ParallelOperationEngine engine;
    private final ServerMetrics metrics;
    private final int maxClients;

    public OperationDispatcher(ParallelOperationEngine engine, ServerMetrics metrics, int maxClients) {
        this.engine = Objects.requireNonNull(engine);
        this.metrics = Objects.requireNonNull(metrics);
        this.maxClients = maxClients;
    }

    public ResponseEnvelope dispatch(RequestEnvelope request) {
        long startNs = System.nanoTime();
        Thread current = Thread.currentThread();
        String clientHandlerLabel = current.getName() + " (id=" + current.threadId() + ")";

        if (request == null || request.operation() == null) {
            return ResponseEnvelope.error(
                    request != null ? request.requestId() : "unknown",
                    request != null ? request.sequence() : 0L,
                    request != null ? request.operation() : null,
                    "BAD_REQUEST",
                    "Operación requerida en la solicitud",
                    new ExecutionMetadata(clientHandlerLabel, List.of(), "NONE", 0, 0L, OffsetDateTime.now().toString()));
        }

        OperationType op = request.operation();
        try {
            EngineResult<?> result = switch (op) {
                case LIST_PATIENT_NAMES -> {
                    metrics.recordRead();
                    yield engine.listPatientNames();
                }
                case LIST_PATIENTS_PAGINATED -> {
                    metrics.recordRead();
                    PaginatedPatientsRequest req = ProtocolCodec.fromJsonNode(request.payload(), PaginatedPatientsRequest.class);
                    yield engine.listPatientsPaginated(req.page(), req.pageSize());
                }
                case GET_PATIENT_DETAIL -> {
                    metrics.recordRead();
                    PatientDetailRequest req = ProtocolCodec.fromJsonNode(request.payload(), PatientDetailRequest.class);
                    LocalDate refDate = (req.workDate() == null || req.workDate().isBlank())
                            ? LocalDate.now()
                            : FechaParser.parse(req.workDate());
                    yield engine.getPatientDetail(req.nombre(), refDate);
                }
                case ADD_PATIENT -> {
                    metrics.recordWrite();
                    AddPatientRequest req = ProtocolCodec.fromJsonNode(request.payload(), AddPatientRequest.class);
                    yield engine.addPatient(req);
                }
                case UPDATE_PATIENT -> {
                    metrics.recordWrite();
                    UpdatePatientRequest req = ProtocolCodec.fromJsonNode(request.payload(), UpdatePatientRequest.class);
                    yield engine.updatePatient(req);
                }
                case DELETE_PATIENT -> {
                    metrics.recordWrite();
                    DeletePatientRequest req = ProtocolCodec.fromJsonNode(request.payload(), DeletePatientRequest.class);
                    yield engine.deletePatient(req.nombre());
                }
                case REGISTER_APPLIED_VACCINE -> {
                    metrics.recordWrite();
                    RegisterVaccineRequest req = ProtocolCodec.fromJsonNode(request.payload(), RegisterVaccineRequest.class);
                    yield engine.registerAppliedVaccine(req);
                }
                case ADD_UPCOMING_VACCINE -> {
                    metrics.recordWrite();
                    RegisterVaccineRequest req = ProtocolCodec.fromJsonNode(request.payload(), RegisterVaccineRequest.class);
                    yield engine.addUpcomingVaccine(req);
                }
                case MODIFY_OR_DELETE_VACCINE -> {
                    metrics.recordWrite();
                    ModifyVaccineRequest req = ProtocolCodec.fromJsonNode(request.payload(), ModifyVaccineRequest.class);
                    yield engine.modifyOrDeleteVaccine(req);
                }
                case FIND_BY_AGE_RANGE -> {
                    metrics.recordRead();
                    AgeRangeRequest req = ProtocolCodec.fromJsonNode(request.payload(), AgeRangeRequest.class);
                    LocalDate workDate = FechaParser.parse(req.workDate());
                    yield engine.findByAgeRange(req.minAge(), req.maxAge(), workDate);
                }
                case UPCOMING_VACCINE_NEXT_7_DAYS -> {
                    metrics.recordRead();
                    UpcomingNext7DaysRequest req = ProtocolCodec.fromJsonNode(request.payload(), UpcomingNext7DaysRequest.class);
                    LocalDate workDate = FechaParser.parse(req.workDate());
                    yield engine.upcomingVaccineNext7Days(req.vaccineName(), workDate);
                }
                case APPLIED_VACCINES_CURRENT_MONTH -> {
                    metrics.recordRead();
                    MonthlyVaccinesRequest req = ProtocolCodec.fromJsonNode(request.payload(), MonthlyVaccinesRequest.class);
                    LocalDate workDate = FechaParser.parse(req.workDate());
                    yield engine.appliedVaccinesCurrentMonth(workDate);
                }
                case STATS_APPLIED_LAST_WEEK -> {
                    metrics.recordRead();
                    MonthlyVaccinesRequest req = ProtocolCodec.fromJsonNode(request.payload(), MonthlyVaccinesRequest.class);
                    LocalDate workDate = FechaParser.parse(req.workDate());
                    yield engine.statsAppliedLastWeek(workDate);
                }
                case STATS_UPCOMING_VACCINE_NEXT_MONTH -> {
                    metrics.recordRead();
                    NextMonthVaccineStatsRequest req = ProtocolCodec.fromJsonNode(
                            request.payload(), NextMonthVaccineStatsRequest.class);
                    LocalDate workDate = FechaParser.parse(req.workDate());
                    yield engine.statsUpcomingVaccineNextMonth(req.vaccineName(), workDate);
                }
                case SEARCH_PATIENTS -> {
                    metrics.recordRead();
                    SearchRequest req = ProtocolCodec.fromJsonNode(request.payload(), SearchRequest.class);
                    yield engine.searchPatients(req.query(), req.criteria());
                }
                case PING_STATUS -> engine.pingStatus(metrics, maxClients);
            };

            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
            ExecutionMetadata meta = new ExecutionMetadata(
                    clientHandlerLabel,
                    result.workerThreads(),
                    result.lockMode(),
                    result.partitions(),
                    durationMs,
                    OffsetDateTime.now().toString());

            return ResponseEnvelope.ok(
                    request.requestId(),
                    request.sequence(),
                    op,
                    meta,
                    ProtocolCodec.toJsonNode(result.data()));

        } catch (IllegalArgumentException ex) {
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
            ExecutionMetadata meta = new ExecutionMetadata(
                    clientHandlerLabel,
                    List.of(),
                    isWriteOp(op) ? "WRITE" : "READ",
                    0,
                    durationMs,
                    OffsetDateTime.now().toString());
            return ResponseEnvelope.error(request.requestId(), request.sequence(), op, "BAD_REQUEST", ex.getMessage(), meta);
        } catch (Exception ex) {
            LOG.error("Error interno procesando operación {} reqId={}", op, request.requestId(), ex);
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
            ExecutionMetadata meta = new ExecutionMetadata(
                    clientHandlerLabel,
                    List.of(),
                    isWriteOp(op) ? "WRITE" : "READ",
                    0,
                    durationMs,
                    OffsetDateTime.now().toString());
            return ResponseEnvelope.error(
                    request.requestId(),
                    request.sequence(),
                    op,
                    "INTERNAL_ERROR",
                    ex.getMessage() != null ? ex.getMessage() : "Error interno del servidor",
                    meta);
        }
    }

    private static boolean isWriteOp(OperationType op) {
        return switch (op) {
            case ADD_PATIENT, UPDATE_PATIENT, DELETE_PATIENT,
                    REGISTER_APPLIED_VACCINE, ADD_UPCOMING_VACCINE, MODIFY_OR_DELETE_VACCINE -> true;
            default -> false;
        };
    }
}
