package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record UpcomingNext7DaysResponse(
        String patientFilter,
        String vaccineName,
        AgendaDateMode dateMode,
        String fromDate,
        String toDate,
        int totalMatched,
        int totalDoses,
        List<MonthlyPatientEntryDto> items) {

    public UpcomingNext7DaysResponse {
        if (dateMode == null) {
            dateMode = AgendaDateMode.NEXT_7_DAYS;
        }
        items = items == null ? List.of() : List.copyOf(items);
    }
}
