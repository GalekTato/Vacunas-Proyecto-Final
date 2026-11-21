package mx.edu.vacunas.common.theme;

/**
 * Paletas fijas oficiales Catppuccin Mocha (Dark) y Catppuccin Latte (Light)
 * con Sapphire como acento principal y Peach como acento secundario.
 */
public record CatppuccinPalette(
        String crust,
        String mantle,
        String base,
        String surface0,
        String surface1,
        String surface2,
        String overlay0,
        String subtext0,
        String text,
        String sapphire,
        String sky,
        String blue,
        String green,
        String peach,
        String yellow,
        String red,
        String teal) {

    public static final CatppuccinPalette MOCHA = new CatppuccinPalette(
            "#11111b", // crust
            "#181825", // mantle
            "#1e1e2e", // base
            "#313244", // surface0
            "#45475a", // surface1
            "#585b70", // surface2
            "#6c7086", // overlay0
            "#a6adc8", // subtext0
            "#cdd6f4", // text
            "#74c7ec", // sapphire (acento principal)
            "#89dceb", // sky (hover acento)
            "#89b4fa", // blue
            "#a6e3a1", // green
            "#fab387", // peach (acento secundario)
            "#f9e2af", // yellow
            "#f38ba8", // red
            "#94e2d5"  // teal
    );

    public static final CatppuccinPalette LATTE = new CatppuccinPalette(
            "#dce0e8", // crust
            "#e6e9ef", // mantle
            "#eff1f5", // base
            "#ccd0da", // surface0
            "#bcc0cc", // surface1
            "#acb0be", // surface2
            "#9ca0b0", // overlay0
            "#6c6f85", // subtext0
            "#4c4f69", // text
            "#209fb5", // sapphire (acento principal)
            "#04a5e5", // sky (hover acento)
            "#1e66f5", // blue
            "#40a02b", // green
            "#fe640b", // peach (acento secundario)
            "#df8e1d", // yellow
            "#d20f39", // red
            "#179299"  // teal
    );

    public static CatppuccinPalette forMode(ThemeMode mode) {
        return mode == ThemeMode.LATTE ? LATTE : MOCHA;
    }

    public static int[] toRgb(String hex) {
        String clean = hex.startsWith("#") ? hex.substring(1) : hex;
        if (clean.length() != 6) {
            throw new IllegalArgumentException("Color hex inválido: " + hex);
        }
        return new int[] {
                Integer.parseInt(clean.substring(0, 2), 16),
                Integer.parseInt(clean.substring(2, 4), 16),
                Integer.parseInt(clean.substring(4, 6), 16)
        };
    }
}
