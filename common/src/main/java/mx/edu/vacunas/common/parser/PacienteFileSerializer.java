package mx.edu.vacunas.common.parser;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.model.Vacuna;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Serialización canónica de registros Paciente hacia el formato de pacientes.txt.
 */
public final class PacienteFileSerializer {

    private PacienteFileSerializer() {
    }

    public static String toLine(Paciente paciente) {
        Objects.requireNonNull(paciente, "El paciente no puede ser nulo");
        validatePatientName(paciente.nombre());
        String nacimiento = FechaParser.format(paciente.fechaNacimiento());
        String aplicadas = formatVacunas(paciente.aplicadas(), false);
        String proximas = formatVacunas(paciente.proximas(), true);
        return paciente.nombre() + "; " + nacimiento + "; " + aplicadas + "; " + proximas;
    }

    public static List<String> toLines(List<Paciente> pacientes) {
        Objects.requireNonNull(pacientes, "La lista de pacientes no puede ser nula");
        return pacientes.stream().map(PacienteFileSerializer::toLine).toList();
    }

    public static void validatePatientName(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente es obligatorio");
        }
        if (nombre.indexOf(';') >= 0 || nombre.indexOf('\n') >= 0 || nombre.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("El nombre del paciente no puede contener ';' ni saltos de línea");
        }
    }

    public static void validateVaccineName(String nombreVacuna) {
        if (nombreVacuna == null || nombreVacuna.isBlank()) {
            throw new IllegalArgumentException("El nombre de la vacuna es obligatorio");
        }
        if (nombreVacuna.indexOf(';') >= 0
                || nombreVacuna.indexOf(',') >= 0
                || nombreVacuna.indexOf('\n') >= 0
                || nombreVacuna.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("El nombre de la vacuna no puede contener ';', ',' ni saltos de línea");
        }
    }

    private static String formatVacunas(List<Vacuna> vacunas, boolean dotWhenEmpty) {
        if (vacunas.isEmpty()) {
            return dotWhenEmpty ? "." : "";
        }
        return vacunas.stream()
                .map(v -> {
                    validateVaccineName(v.nombre());
                    return v.nombre() + ", " + FechaParser.format(v.fecha());
                })
                .collect(Collectors.joining(", "));
    }
}
