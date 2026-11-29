package mx.edu.vacunas.common.model;

import mx.edu.vacunas.common.parser.NombreFormato;

import java.time.LocalDate;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Entidad inmutable de paciente pediátrico y su esquema de vacunación.
 */
public record Paciente(
        String nombre,
        LocalDate fechaNacimiento,
        List<Vacuna> aplicadas,
        List<Vacuna> proximas) {

    public static final Comparator<Paciente> ALPHABETICAL_COMPARATOR =
            Comparator.comparing(Paciente::claveOrden)
                    .thenComparing(Paciente::nombreVisible)
                    .thenComparing(Paciente::nombre);

    public Paciente {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente no puede estar vacío");
        }
        Objects.requireNonNull(fechaNacimiento, "La fecha de nacimiento es obligatoria");
        Objects.requireNonNull(aplicadas, "La lista de vacunas aplicadas no puede ser nula");
        Objects.requireNonNull(proximas, "La lista de vacunas próximas no puede ser nula");
        nombre = nombre.trim();
        aplicadas = List.copyOf(aplicadas);
        proximas = List.copyOf(proximas);
    }

    public String nombreVisible() {
        return NombreFormato.toDisplayName(nombre);
    }

    public String claveOrden() {
        return NombreFormato.normalizeForSearch(nombre);
    }

    /**
     * Edad exacta cumplida a la fecha de referencia (equivalente al cálculo C++).
     * Si fechaReferencia es anterior al nacimiento, retorna 0 de forma segura.
     */
    public int calcularEdad(LocalDate fechaReferencia) {
        Objects.requireNonNull(fechaReferencia, "La fecha de referencia es obligatoria");
        if (fechaReferencia.isBefore(fechaNacimiento)) {
            return 0;
        }
        return Period.between(fechaNacimiento, fechaReferencia).getYears();
    }
}
