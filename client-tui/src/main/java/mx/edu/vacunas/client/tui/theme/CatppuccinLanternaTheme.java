package mx.edu.vacunas.client.tui.theme;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.SimpleTheme;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

/**
 * Constructor de temas True-Color (24-bit RGB) para Lanterna usando
 * Catppuccin Sapphire (acento principal) y Peach (acento secundario).
 */
public final class CatppuccinLanternaTheme {

    private CatppuccinLanternaTheme() {
    }

    public static SimpleTheme buildLanternaTheme(ThemeMode mode) {
        CatppuccinPalette p = CatppuccinPalette.forMode(mode);
        TextColor.RGB selectedFg = rgb(mode == ThemeMode.LATTE ? p.base() : p.crust());
        return SimpleTheme.makeTheme(
                true,
                rgb(p.text()),     // baseForeground
                rgb(p.base()),     // baseBackground
                rgb(p.text()),     // editableForeground
                rgb(p.surface0()), // editableBackground
                selectedFg,        // selectedForeground
                rgb(p.sapphire()), // selectedBackground (Sapphire)
                rgb(p.mantle())    // guiBackground
        );
    }

    public static TextColor.RGB rgb(String hex) {
        int[] c = CatppuccinPalette.toRgb(hex);
        return new TextColor.RGB(c[0], c[1], c[2]);
    }
}
