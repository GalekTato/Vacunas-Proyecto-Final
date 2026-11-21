package mx.edu.vacunas.client.gui.ui.components;

import mx.edu.vacunas.client.gui.theme.GuiThemeListener;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * Contenedor tipo tarjeta con esquinas redondeadas y borde sutil Catppuccin.
 * Registra y libera su listener de tema según su ciclo de vida en el árbol Swing (addNotify/removeNotify).
 */
public class RoundedCardPanel extends JPanel {

    public enum SurfaceRole {
        SURFACE0,
        MANTLE,
        CRUST
    }

    private final SurfaceRole role;
    private final int arc;
    private final GuiThemeListener themeListener = (mode, palette) -> applyPalette(palette);
    private Color fillColor;
    private Color borderColor;

    public RoundedCardPanel(LayoutManager layout, SurfaceRole role, int arc, int pad) {
        super(layout);
        this.role = role;
        this.arc = arc;
        setOpaque(false);
        setBorder(new EmptyBorder(pad, pad, pad, pad));
        applyPalette(ThemeManager.palette());
    }

    public RoundedCardPanel(LayoutManager layout) {
        this(layout, SurfaceRole.SURFACE0, 14, 16);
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

    public final void applyPalette(CatppuccinPalette p) {
        String bgHex = switch (role) {
            case MANTLE -> p.mantle();
            case CRUST -> p.crust();
            case SURFACE0 -> p.surface0();
        };
        this.fillColor = ThemeManager.color(bgHex);
        this.borderColor = ThemeManager.color(p.surface1());
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Shape shape = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, arc, arc);
            g2.setColor(fillColor);
            g2.fill(shape);
            g2.setColor(borderColor);
            g2.draw(shape);
        } finally {
            g2.dispose();
        }
        super.paintComponent(g);
    }
}
