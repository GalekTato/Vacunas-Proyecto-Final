package mx.edu.vacunas.common.protocol.dto;

public record UpcomingNext7DaysRequest(
        String vaccineName,
        String workDate) {
}
