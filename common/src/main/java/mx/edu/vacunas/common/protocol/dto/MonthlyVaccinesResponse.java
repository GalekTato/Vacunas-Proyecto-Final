package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record MonthlyVaccinesResponse(
        String workDate,
        int month,
        int year,
        int totalMatched,
        List<MonthlyPatientEntryDto> items) {

    public MonthlyVaccinesResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
