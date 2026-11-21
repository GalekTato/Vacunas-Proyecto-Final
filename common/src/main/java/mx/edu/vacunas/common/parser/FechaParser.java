package mx.edu.vacunas.common.parser;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Objects;

/**
 * Validación y formateo estricto de fechas en formato DD/MM/AAAA
 * (incluyendo días por mes y años bisiestos).
 */
public final class FechaParser {

    public static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private FechaParser() {
    }

    public static LocalDate parse(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException("La fecha no puede estar vacía (formato esperado DD/MM/AAAA)");
        }
        String trimmed = texto.trim();
        try {
            return LocalDate.parse(trimmed, FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "Fecha inválida '" + trimmed + "' (se requiere DD/MM/AAAA válido en calendario gregoriano)", ex);
        }
    }

    public static String format(LocalDate fecha) {
        Objects.requireNonNull(fecha, "La fecha es obligatoria");
        return FORMATTER.format(fecha);
    }

    public static boolean isValid(String texto) {
        if (texto == null || texto.isBlank()) {
            return false;
        }
        try {
            parse(texto);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
