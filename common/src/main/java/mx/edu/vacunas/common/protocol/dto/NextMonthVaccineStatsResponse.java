package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record NextMonthVaccineStatsResponse(
        String vaccineName,
        int targetMonth,
        int targetYear,
        int totalDosesScheduled,
        int totalPatients,
        List<MonthlyPatientEntryDto> breakdown) {

    public NextMonthVaccineStatsResponse {
        breakdown = breakdown == null ? List.of() : List.copyOf(breakdown);
    }
}
