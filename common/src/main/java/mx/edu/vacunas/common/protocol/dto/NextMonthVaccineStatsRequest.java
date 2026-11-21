package mx.edu.vacunas.common.protocol.dto;

public record NextMonthVaccineStatsRequest(
        String vaccineName,
        String workDate) {
}
