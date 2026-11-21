package mx.edu.vacunas.common.parser;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.model.Vacuna;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Parser robusto de pacientes.txt compatible con la práctica base en C++ y sus casos borde reales:
 * - split(";", -1) para preservar campos vacíos finales.
 * - Normalización de línea con ";" final sobrante (ej. línea 10: "...; ;").
 * - Preservación de comas internas en el nombre del paciente.
 * - Listas de vacunas vacías o con ".".
 */
public final class PacienteFileParser {

    private PacienteFileParser() {
    }

    public static ParseResult parseFile(Path filePath) throws IOException {
        Objects.requireNonNull(filePath, "La ruta de pacientes.txt es obligatoria");
        List<String> lines = Files.readAllLines(filePath, StandardCharsets.UTF_8);
        return parseLines(lines);
    }

    public static ParseResult parseLines(List<String> lines) {
        Objects.requireNonNull(lines, "La lista de líneas no puede ser nula");
        List<Paciente> pacientes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            int lineNumber = i + 1;
            String rawLine = lines.get(i);
            if (rawLine == null) {
                continue;
            }
            if (i == 0 && rawLine.startsWith("\uFEFF")) {
                rawLine = rawLine.substring(1);
            }
            if (rawLine.isBlank()) {
                continue;
            }
            try {
                pacientes.add(parseLine(rawLine));
            } catch (IllegalArgumentException ex) {
                warnings.add("Línea " + lineNumber + " ignorada: " + ex.getMessage());
            }
        }

        return new ParseResult(pacientes, warnings);
    }

    public static Paciente parseLine(String linea) {
        if (linea == null || linea.isBlank()) {
            throw new IllegalArgumentException("Línea vacía");
        }
        String sanitized = linea.startsWith("\uFEFF") ? linea.substring(1) : linea;
        String[] rawFields = sanitized.split(";", -1);

        // Caso borde real (línea 10 de pacientes.txt): "...; influenza, 02/10/2026; ;"
        if (rawFields.length == 5 && rawFields[4].isBlank()) {
            rawFields = Arrays.copyOf(rawFields, 4);
        }

        if (rawFields.length != 4) {
            throw new IllegalArgumentException(
                    "Se esperaban 4 campos separados por ';', pero se encontraron " + rawFields.length);
        }

        String nombre = rawFields[0].trim();
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("El nombre del paciente está vacío");
        }

        LocalDate nacimiento = FechaParser.parse(rawFields[1].trim());
        List<Vacuna> aplicadas = parseVacunas(rawFields[2]);
        List<Vacuna> proximas = parseVacunas(rawFields[3]);

        return new Paciente(nombre, nacimiento, aplicadas, proximas);
    }

    public static List<Vacuna> parseVacunas(String campo) {
        if (campo == null) {
            return List.of();
        }
        String contenido = campo.trim();
        if (contenido.isEmpty() || ".".equals(contenido)) {
            return List.of();
        }

        String[] tokens = contenido.split(",", -1);
        if (tokens.length % 2 != 0) {
            throw new IllegalArgumentException(
                    "Lista de vacunas incompleta (se esperan parejas 'vacuna, DD/MM/AAAA'): " + contenido);
        }

        List<Vacuna> vacunas = new ArrayList<>(tokens.length / 2);
        for (int i = 0; i < tokens.length; i += 2) {
            String nombreVacuna = tokens[i].trim();
            String fechaTexto = tokens[i + 1].trim();
            if (nombreVacuna.isEmpty()) {
                throw new IllegalArgumentException("Nombre de vacuna vacío en: " + contenido);
            }
            vacunas.add(new Vacuna(nombreVacuna, FechaParser.parse(fechaTexto)));
        }
        return List.copyOf(vacunas);
    }
}
