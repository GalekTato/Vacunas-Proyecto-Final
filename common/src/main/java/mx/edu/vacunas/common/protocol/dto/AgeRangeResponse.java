package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record AgeRangeResponse(
        int minAge,
        int maxAge,
        String workDate,
        int totalMatched,
        List<PatientWithAgeDto> items) {

    public AgeRangeResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
