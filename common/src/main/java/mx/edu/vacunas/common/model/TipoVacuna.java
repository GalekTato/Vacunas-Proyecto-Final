package mx.edu.vacunas.common.model;

/**
 * Clasificación de vacunas dentro del expediente de un paciente.
 */
public enum TipoVacuna {
    APLICADA,
    PROXIMA;

    public static TipoVacuna fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("El tipo de vacuna es obligatorio (APLICADA o PROXIMA)");
        }
        return switch (raw.trim().toUpperCase()) {
            case "APLICADA", "APLICADAS" -> APLICADA;
            case "PROXIMA", "PROXIMAS", "PRÓXIMA", "PRÓXIMAS" -> PROXIMA;
            default -> throw new IllegalArgumentException("Tipo de vacuna inválido: " + raw);
        };
    }
}
