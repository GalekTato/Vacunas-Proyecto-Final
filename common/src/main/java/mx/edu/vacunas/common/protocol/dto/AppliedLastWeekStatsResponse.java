package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record AppliedLastWeekStatsResponse(
        String fromDate,
        String toDate,
        int totalVaccinesApplied,
        int totalPatients,
        List<MonthlyPatientEntryDto> breakdown) {

    public AppliedLastWeekStatsResponse {
        breakdown = breakdown == null ? List.of() : List.copyOf(breakdown);
    }
}
