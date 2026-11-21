package mx.edu.vacunas.client.gui.ui.components;

import mx.edu.vacunas.client.gui.theme.GuiThemeListener;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Function;

/**
 * Chip rectangular suavemente redondeado (arc=10 por defecto) con color semántico Catppuccin
 * e icono vectorial opcional. Nunca se estira en óvalos y gestiona su listener por ciclo de vida.
 */
public class BadgeChip extends JLabel {

    private final int arc;
    private Function<CatppuccinPalette, String> accentExtractor;
    private Function<Color, Icon> iconBuilder;
    private final GuiThemeListener themeListener = (mode, palette) -> applyPalette(palette);
    private Color bgColor;
    private Color borderColor;

    public BadgeChip(String text, Function<CatppuccinPalette, String> accentExtractor, boolean monospace) {
        this(text, accentExtractor, monospace, 10, null);
    }

    public BadgeChip(String text, Function<CatppuccinPalette, String> accentExtractor) {
        this(text, accentExtractor, false, 10, null);
    }

    public BadgeChip(
            String text,
            Function<CatppuccinPalette, String> accentExtractor,
            boolean monospace,
            int arc,
            Function<Color, Icon> iconBuilder) {
        super(text);
        this.arc = arc;
        this.accentExtractor = accentExtractor;
        this.iconBuilder = iconBuilder;
        setOpaque(false);
        setIconTextGap(6);
        setBorder(new EmptyBorder(5, 10, 5, 10));
        setFont(monospace ? ThemeManager.monoFont().deriveFont(Font.BOLD, 11.5f) : ThemeManager.uiBoldFont().deriveFont(12f));
        applyPalette(ThemeManager.palette());
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        ThemeManager.addListener(themeListener);
        applyPalette(ThemeManager.palette());
    }

    @Override
    public void removeNotify() {
        ThemeManager.removeListener(themeListener);
        super.removeNotify();
    }

    public void setAccent(Function<CatppuccinPalette, String> accentExtractor) {
        this.accentExtractor = accentExtractor;
        applyPalette(ThemeManager.palette());
    }

    public void setIconBuilder(Function<Color, Icon> iconBuilder) {
        this.iconBuilder = iconBuilder;
        applyPalette(ThemeManager.palette());
    }

    public final void applyPalette(CatppuccinPalette p) {
        if (accentExtractor == null) {
            return;
        }
        String hex = accentExtractor.apply(p);
        Color fg = ThemeManager.color(hex);
        setForeground(fg);
        this.bgColor = ThemeManager.colorWithAlpha(hex, 34);
        this.borderColor = ThemeManager.colorWithAlpha(hex, 115);
        if (iconBuilder != null) {
            setIcon(iconBuilder.apply(fg));
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape rect = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, arc, arc);
            g2.setColor(bgColor);
            g2.fill(rect);
            g2.setColor(borderColor);
            g2.draw(rect);
        } finally {
            g2.dispose();
        }
        super.paintComponent(g);
    }
}
