package mx.edu.vacunas.common.protocol.dto;

public record UpcomingNext7DaysRequest(
        String patientName,
        String vaccineName,
        String workDate,
        AgendaDateMode dateMode) {

    public UpcomingNext7DaysRequest {
        if (dateMode == null) {
            dateMode = AgendaDateMode.NEXT_7_DAYS;
        }
    }

    public UpcomingNext7DaysRequest(String vaccineName, String workDate) {
        this(null, vaccineName, workDate, AgendaDateMode.NEXT_7_DAYS);
    }
}
