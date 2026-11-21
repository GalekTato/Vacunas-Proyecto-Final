package mx.edu.vacunas.client.gui.theme;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.extras.FlatAnimatedLafChange;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Gestor central del sistema visual Catppuccin (Mocha / Latte) con transición animada en vivo.
 */
public final class ThemeManager {

    private static volatile ThemeMode currentMode = ThemeMode.MOCHA;
    private static volatile boolean sourceRegistered = false;
    private static final List<GuiThemeListener> LISTENERS = new CopyOnWriteArrayList<>();

    private static final Font UI_FONT = resolveFont(
            new String[]{"Inter", "Noto Sans", "Ubuntu", "Cantarell", Font.SANS_SERIF},
            Font.PLAIN,
            13);
    private static final Font UI_FONT_BOLD = UI_FONT.deriveFont(Font.BOLD);
    private static final Font MONO_FONT = resolveFont(
            new String[]{"JetBrains Mono", "Fira Code", "Noto Sans Mono", Font.MONOSPACED},
            Font.PLAIN,
            12);

    private ThemeManager() {
    }

    public static void applyInitial(ThemeMode mode) {
        ensureDefaultsRegistered();
        currentMode = mode == null ? ThemeMode.MOCHA : mode;
        UIManager.put("defaultFont", UI_FONT);
        setupLaf(currentMode);
    }

    public static ThemeMode currentMode() {
        return currentMode;
    }

    public static CatppuccinPalette palette() {
        return CatppuccinPalette.forMode(currentMode);
    }

    public static Font uiFont() {
        return UI_FONT;
    }

    public static Font uiBoldFont() {
        return UI_FONT_BOLD;
    }

    public static Font monoFont() {
        return MONO_FONT;
    }

    public static void addListener(GuiThemeListener listener) {
        if (listener != null && !LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(GuiThemeListener listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    public static void toggleTheme() {
        switchTo(currentMode.toggle());
    }

    public static void switchTo(ThemeMode nextMode) {
        if (nextMode == null || nextMode == currentMode) {
            return;
        }
        Runnable task = () -> {
            ensureDefaultsRegistered();
            FlatAnimatedLafChange.showSnapshot();
            currentMode = nextMode;
            setupLaf(nextMode);
            FlatLaf.updateUI();
            CatppuccinPalette palette = palette();
            for (GuiThemeListener listener : LISTENERS) {
                listener.onThemeChanged(nextMode, palette);
            }
            FlatAnimatedLafChange.hideSnapshotWithAnimation();
        };
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        } else {
            SwingUtilities.invokeLater(task);
        }
    }

    public static Color color(String hex) {
        int[] rgb = CatppuccinPalette.toRgb(hex);
        return new Color(rgb[0], rgb[1], rgb[2]);
    }

    public static Color colorWithAlpha(String hex, int alpha) {
        int[] rgb = CatppuccinPalette.toRgb(hex);
        return new Color(rgb[0], rgb[1], rgb[2], alpha);
    }

    private static synchronized void ensureDefaultsRegistered() {
        if (!sourceRegistered) {
            FlatLaf.registerCustomDefaultsSource("mx.edu.vacunas.client.gui.theme");
            sourceRegistered = true;
        }
    }

    private static void setupLaf(ThemeMode mode) {
        if (mode == ThemeMode.LATTE) {
            CatppuccinLatteLaf.setup();
        } else {
            CatppuccinMochaLaf.setup();
        }
        UIManager.put("defaultFont", UI_FONT);
    }

    private static Font resolveFont(String[] candidates, int style, int size) {
        Set<String> available = Set.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String candidate : candidates) {
            if (available.contains(candidate)) {
                return new Font(candidate, style, size);
            }
        }
        return new Font(candidates[candidates.length - 1], style, size);
    }
}
