package mx.edu.vacunas.client.gui.theme;

import com.formdev.flatlaf.FlatLightLaf;

/**
 * Tema FlatLaf claro basado en Catppuccin Latte.
 */
public class CatppuccinLatteLaf extends FlatLightLaf {

    public static boolean setup() {
        return setup(new CatppuccinLatteLaf());
    }

    @Override
    public String getName() {
        return "CatppuccinLatteLaf";
    }

    @Override
    public String getDescription() {
        return "Catppuccin Latte Look and Feel";
    }
}
