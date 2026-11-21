package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record PatientNamesResponse(
        int totalPatients,
        List<String> names) {

    public PatientNamesResponse {
        names = names == null ? List.of() : List.copyOf(names);
    }
}
