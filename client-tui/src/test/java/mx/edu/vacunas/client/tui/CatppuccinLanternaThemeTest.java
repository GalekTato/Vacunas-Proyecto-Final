package mx.edu.vacunas.client.tui;

import com.googlecode.lanterna.graphics.SimpleTheme;
import mx.edu.vacunas.client.tui.theme.CatppuccinLanternaTheme;
import mx.edu.vacunas.common.theme.ThemeMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class CatppuccinLanternaThemeTest {

    @Test
    void buildsMochaAndLatteThemes() {
        SimpleTheme mocha = CatppuccinLanternaTheme.buildLanternaTheme(ThemeMode.MOCHA);
        SimpleTheme latte = CatppuccinLanternaTheme.buildLanternaTheme(ThemeMode.LATTE);
        assertNotNull(mocha.getDefaultDefinition());
        assertNotNull(latte.getDefaultDefinition());
    }
}
