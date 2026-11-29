package mx.edu.vacunas.common.protocol.dto;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.NombreFormato;

import java.util.List;

public record PacienteDto(
        String nombre,
        String fechaNacimiento,
        List<VacunaDto> aplicadas,
        List<VacunaDto> proximas) {

    public PacienteDto {
        aplicadas = aplicadas == null ? List.of() : List.copyOf(aplicadas);
        proximas = proximas == null ? List.of() : List.copyOf(proximas);
    }

    public String nombreVisible() {
        return NombreFormato.toDisplayName(nombre);
    }

    public static PacienteDto fromModel(Paciente paciente) {
        return new PacienteDto(
                paciente.nombre(),
                FechaParser.format(paciente.fechaNacimiento()),
                paciente.aplicadas().stream().map(VacunaDto::fromModel).toList(),
                paciente.proximas().stream().map(VacunaDto::fromModel).toList());
    }
}
