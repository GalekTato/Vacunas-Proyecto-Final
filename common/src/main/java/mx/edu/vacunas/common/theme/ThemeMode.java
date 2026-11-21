package mx.edu.vacunas.common.theme;

/**
 * Modos de tema soportados dinámicamente en GUI y TUI.
 */
public enum ThemeMode {
    MOCHA("Catppuccin Mocha"),
    LATTE("Catppuccin Latte");

    private final String displayName;

    ThemeMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public ThemeMode toggle() {
        return this == MOCHA ? LATTE : MOCHA;
    }

    public static ThemeMode fromArg(String raw) {
        if (raw == null || raw.isBlank()) {
            return MOCHA;
        }
        return switch (raw.trim().toLowerCase()) {
            case "mocha", "dark", "oscuro" -> MOCHA;
            case "latte", "light", "claro" -> LATTE;
            default -> throw new IllegalArgumentException("Tema inválido: " + raw + " (use mocha o latte)");
        };
    }
}
