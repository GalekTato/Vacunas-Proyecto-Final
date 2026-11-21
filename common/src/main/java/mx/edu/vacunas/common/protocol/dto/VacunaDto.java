package mx.edu.vacunas.common.protocol.dto;

import mx.edu.vacunas.common.model.Vacuna;
import mx.edu.vacunas.common.parser.FechaParser;

public record VacunaDto(String nombre, String fecha) {
    public static VacunaDto fromModel(Vacuna vacuna) {
        return new VacunaDto(vacuna.nombre(), FechaParser.format(vacuna.fecha()));
    }
}
