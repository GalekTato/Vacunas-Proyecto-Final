package mx.edu.vacunas.client.gui.theme;

import com.formdev.flatlaf.FlatDarkLaf;

/**
 * Tema FlatLaf oscuro basado en Catppuccin Mocha.
 */
public class CatppuccinMochaLaf extends FlatDarkLaf {

    public static boolean setup() {
        return setup(new CatppuccinMochaLaf());
    }

    @Override
    public String getName() {
        return "CatppuccinMochaLaf";
    }

    @Override
    public String getDescription() {
        return "Catppuccin Mocha Look and Feel";
    }
}
