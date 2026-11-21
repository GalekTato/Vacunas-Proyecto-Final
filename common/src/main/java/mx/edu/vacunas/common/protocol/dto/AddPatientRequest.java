package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record AddPatientRequest(
        String nombre,
        String fechaNacimiento,
        List<VacunaDto> aplicadas,
        List<VacunaDto> proximas) {

    public AddPatientRequest {
        aplicadas = aplicadas == null ? List.of() : List.copyOf(aplicadas);
        proximas = proximas == null ? List.of() : List.copyOf(proximas);
    }
}
