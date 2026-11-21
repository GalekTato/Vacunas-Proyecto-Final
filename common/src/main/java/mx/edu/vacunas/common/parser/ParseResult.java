package mx.edu.vacunas.common.parser;

import mx.edu.vacunas.common.model.Paciente;

import java.util.List;
import java.util.Objects;

/**
 * Resultado de analizar un archivo o lista de líneas de pacientes.
 */
public record ParseResult(List<Paciente> pacientes, List<String> warnings) {
    public ParseResult {
        Objects.requireNonNull(pacientes);
        Objects.requireNonNull(warnings);
        pacientes = List.copyOf(pacientes);
        warnings = List.copyOf(warnings);
    }
}
