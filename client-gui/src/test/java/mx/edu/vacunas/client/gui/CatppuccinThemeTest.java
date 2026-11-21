package mx.edu.vacunas.client.gui;

import mx.edu.vacunas.client.gui.theme.CatppuccinLatteLaf;
import mx.edu.vacunas.client.gui.theme.CatppuccinMochaLaf;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.VectorIcons;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;
import org.junit.jupiter.api.Test;

import java.awt.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class CatppuccinThemeTest {

    @Test
    void lafClassesResourcesAndSapphirePeachPaletteLoadWithoutMauve() throws Exception {
        CatppuccinMochaLaf mocha = new CatppuccinMochaLaf();
        CatppuccinLatteLaf latte = new CatppuccinLatteLaf();
        assertEquals("CatppuccinMochaLaf", mocha.getName());
        assertEquals("CatppuccinLatteLaf", latte.getName());

        assertEquals("#74c7ec", CatppuccinPalette.MOCHA.sapphire());
        assertEquals("#fab387", CatppuccinPalette.MOCHA.peach());
        assertEquals("#209fb5", CatppuccinPalette.LATTE.sapphire());
        assertEquals("#fe640b", CatppuccinPalette.LATTE.peach());

        String[] paths = {
                "/mx/edu/vacunas/client/gui/theme/FlatLaf.properties",
                "/mx/edu/vacunas/client/gui/theme/CatppuccinMochaLaf.properties",
                "/mx/edu/vacunas/client/gui/theme/CatppuccinLatteLaf.properties"
        };
        for (String path : paths) {
            try (InputStream in = CatppuccinThemeTest.class.getResourceAsStream(path)) {
                assertNotNull(in, "Falta recurso: " + path);
                String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertFalse(content.contains("#cba6f7"), "No debe contener Mauve Mocha");
                assertFalse(content.contains("#8839ef"), "No debe contener Mauve Latte");
            }
        }

        assertNotNull(ThemeManager.color(CatppuccinPalette.MOCHA.sapphire()));
        assertEquals(ThemeMode.MOCHA, ThemeMode.LATTE.toggle());
        assertNotNull(VectorIcons.sun(Color.ORANGE, 16));
        assertNotNull(VectorIcons.moon(Color.CYAN, 16));
    }
}
