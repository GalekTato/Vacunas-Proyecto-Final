package mx.edu.vacunas.common.protocol.dto;

import java.util.List;

public record MonthlyPatientEntryDto(
        String nombre,
        int edad,
        List<VacunaDto> vacunas) {

    public MonthlyPatientEntryDto {
        vacunas = vacunas == null ? List.of() : List.copyOf(vacunas);
    }
}
