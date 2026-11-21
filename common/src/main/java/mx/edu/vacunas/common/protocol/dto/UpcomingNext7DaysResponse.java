package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record UpcomingNext7DaysResponse(
        String vaccineName,
        String fromDate,
        String toDate,
        int totalMatched,
        List<MonthlyPatientEntryDto> items) {

    public UpcomingNext7DaysResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
