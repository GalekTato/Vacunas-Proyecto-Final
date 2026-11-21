package mx.edu.vacunas.common.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Representación inmutable de una vacuna aplicada o programada.
 */
public record Vacuna(String nombre, LocalDate fecha) {
    public Vacuna {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la vacuna no puede estar vacío");
        }
        Objects.requireNonNull(fecha, "La fecha de la vacuna es obligatoria");
        nombre = nombre.trim();
    }
}
