package mx.edu.vacunas.common.protocol.dto;

/**
 * Modo de filtrado por fecha en consultas de Agenda de vacunas próximas.
 */
public enum AgendaDateMode {
    NEXT_7_DAYS("Próximos 7 días"),
    EXACT_DATE("Fecha exacta"),
    ANY_DATE("Cualquier fecha");

    private final String displayName;

    AgendaDateMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
