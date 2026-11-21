package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record SearchResponse(
        String query,
        SearchCriteria criteria,
        int totalMatched,
        List<PacienteDto> items) {

    public SearchResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
