package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record PaginatedPatientsResponse(
        int page,
        int pageSize,
        int totalPatients,
        int totalPages,
        List<PacienteDto> items) {

    public PaginatedPatientsResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
