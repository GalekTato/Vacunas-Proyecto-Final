package mx.edu.vacunas.client.gui.theme;

import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

/**
 * Listener para actualizar colores personalizados de tarjetas y chips tras cambiar de tema.
 */
@FunctionalInterface
public interface GuiThemeListener {
    void onThemeChanged(ThemeMode mode, CatppuccinPalette palette);
}
