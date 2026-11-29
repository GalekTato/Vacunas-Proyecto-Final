package mx.edu.vacunas.client.core;

import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.OperationType;
import mx.edu.vacunas.common.protocol.ProtocolCodec;
import mx.edu.vacunas.common.protocol.ResponseEnvelope;
import mx.edu.vacunas.common.protocol.dto.*;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Fachada tipada de alto nivel desacoplada de las interfaces TUI y GUI.
 */
public final class VacunasClientService implements AutoCloseable {

    private final VacunasTcpClient tcpClient;

    public VacunasClientService(String clientLabel) {
        this.tcpClient = new VacunasTcpClient(clientLabel);
    }

    public void connect(String host, int port) {
        tcpClient.connect(host, port);
    }

    public void disconnect() {
        tcpClient.disconnect();
    }

    public boolean isConnected() {
        return tcpClient.isConnected();
    }

    public String host() {
        return tcpClient.host();
    }

    public int port() {
        return tcpClient.port();
    }

    public ServiceResult<ServerStatusResponse> ping() {
        return execute(OperationType.PING_STATUS, null, ServerStatusResponse.class);
    }

    public ServiceResult<PatientNamesResponse> listPatientNames() {
        return execute(OperationType.LIST_PATIENT_NAMES, null, PatientNamesResponse.class);
    }

    public ServiceResult<PaginatedPatientsResponse> listPatientsPaginated(int page, int pageSize) {
        return execute(
                OperationType.LIST_PATIENTS_PAGINATED,
                new PaginatedPatientsRequest(page, pageSize),
                PaginatedPatientsResponse.class);
    }

    public ServiceResult<PatientDetailResponse> getPatientDetail(String nombre, LocalDate workDate) {
        String formattedDate = workDate != null ? FechaParser.format(workDate) : null;
        return execute(
                OperationType.GET_PATIENT_DETAIL,
                new PatientDetailRequest(nombre, formattedDate),
                PatientDetailResponse.class);
    }

    public ServiceResult<AddPatientResponse> addPatient(AddPatientRequest request) {
        return execute(OperationType.ADD_PATIENT, request, AddPatientResponse.class);
    }

    public ServiceResult<UpdatePatientResponse> updatePatient(UpdatePatientRequest request) {
        return execute(OperationType.UPDATE_PATIENT, request, UpdatePatientResponse.class);
    }

    public ServiceResult<DeletePatientResponse> deletePatient(String nombre) {
        return execute(OperationType.DELETE_PATIENT, new DeletePatientRequest(nombre), DeletePatientResponse.class);
    }

    public ServiceResult<RegisterVaccineResponse> registerAppliedVaccine(RegisterVaccineRequest request) {
        return execute(OperationType.REGISTER_APPLIED_VACCINE, request, RegisterVaccineResponse.class);
    }

    public ServiceResult<RegisterVaccineResponse> addUpcomingVaccine(RegisterVaccineRequest request) {
        return execute(OperationType.ADD_UPCOMING_VACCINE, request, RegisterVaccineResponse.class);
    }

    public ServiceResult<ModifyVaccineResponse> modifyOrDeleteVaccine(ModifyVaccineRequest request) {
        return execute(OperationType.MODIFY_OR_DELETE_VACCINE, request, ModifyVaccineResponse.class);
    }

    public ServiceResult<AgeRangeResponse> findByAgeRange(int minAge, int maxAge, LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        return execute(
                OperationType.FIND_BY_AGE_RANGE,
                new AgeRangeRequest(minAge, maxAge, FechaParser.format(workDate)),
                AgeRangeResponse.class);
    }

    public ServiceResult<UpcomingNext7DaysResponse> upcomingVaccineNext7Days(String vaccineName, LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        return searchAgenda(new UpcomingNext7DaysRequest(
                null,
                vaccineName,
                FechaParser.format(workDate),
                AgendaDateMode.NEXT_7_DAYS));
    }

    public ServiceResult<UpcomingNext7DaysResponse> searchAgenda(UpcomingNext7DaysRequest request) {
        Objects.requireNonNull(request, "Los criterios de agenda son obligatorios");
        return execute(
                OperationType.UPCOMING_VACCINE_NEXT_7_DAYS,
                request,
                UpcomingNext7DaysResponse.class);
    }

    public ServiceResult<MonthlyVaccinesResponse> appliedVaccinesCurrentMonth(LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        return execute(
                OperationType.APPLIED_VACCINES_CURRENT_MONTH,
                new MonthlyVaccinesRequest(FechaParser.format(workDate)),
                MonthlyVaccinesResponse.class);
    }

    public ServiceResult<AppliedLastWeekStatsResponse> statsAppliedLastWeek(LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        return execute(
                OperationType.STATS_APPLIED_LAST_WEEK,
                new MonthlyVaccinesRequest(FechaParser.format(workDate)),
                AppliedLastWeekStatsResponse.class);
    }

    public ServiceResult<NextMonthVaccineStatsResponse> statsUpcomingVaccineNextMonth(
            String vaccineName,
            LocalDate workDate) {
        Objects.requireNonNull(workDate, "La fecha de trabajo es obligatoria");
        return execute(
                OperationType.STATS_UPCOMING_VACCINE_NEXT_MONTH,
                new NextMonthVaccineStatsRequest(vaccineName, FechaParser.format(workDate)),
                NextMonthVaccineStatsResponse.class);
    }

    public ServiceResult<SearchResponse> searchPatients(String query, SearchCriteria criteria) {
        return execute(
                OperationType.SEARCH_PATIENTS,
                new SearchRequest(query, criteria),
                SearchResponse.class);
    }

    private <T> ServiceResult<T> execute(OperationType op, Object payload, Class<T> responseType) {
        ResponseEnvelope env = tcpClient.send(op, payload);
        if (!env.isOk()) {
            throw new ClientException(env.errorCode(), env.errorMessage());
        }
        T data = ProtocolCodec.fromJsonNode(env.data(), responseType);
        return new ServiceResult<>(data, env.meta(), env.sequence(), env.requestId());
    }

    @Override
    public void close() {
        tcpClient.close();
    }
}
