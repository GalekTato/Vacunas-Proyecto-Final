package mx.edu.vacunas.common.protocol.dto;

public record AgeRangeRequest(
        int minAge,
        int maxAge,
        String workDate) {
}
