package mx.edu.vacunas.client.gui.ui.components;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.function.BiConsumer;

/**
 * Iconografía vectorial dibujada en Graphics2D (anti-aliased) para evitar
 * caracteres rotos o glifos emoji faltantes en Linux.
 */
public final class VectorIcons {

    private VectorIcons() {
    }

    public static Icon sun(Color color, int size) {
        return create(size, color, (g2, s) -> {
            float c = s / 2f;
            float r = s * 0.22f;
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(c - r, c - r, r * 2, r * 2));
            for (int i = 0; i < 8; i++) {
                double ang = i * Math.PI / 4.0;
                float x1 = c + (float) Math.cos(ang) * (s * 0.32f);
                float y1 = c + (float) Math.sin(ang) * (s * 0.32f);
                float x2 = c + (float) Math.cos(ang) * (s * 0.44f);
                float y2 = c + (float) Math.sin(ang) * (s * 0.44f);
                g2.drawLine(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2));
            }
        });
    }

    public static Icon moon(Color color, int size) {
        return create(size, color, (g2, s) -> {
            Area outer = new Area(new Ellipse2D.Float(s * 0.16f, s * 0.14f, s * 0.70f, s * 0.70f));
            Area cutout = new Area(new Ellipse2D.Float(s * 0.36f, s * 0.08f, s * 0.62f, s * 0.62f));
            outer.subtract(cutout);
            g2.fill(outer);
        });
    }

    public static Icon chevronLeft(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D p = new Path2D.Float();
            p.moveTo(s * 0.62, s * 0.22);
            p.lineTo(s * 0.34, s * 0.50);
            p.lineTo(s * 0.62, s * 0.78);
            g2.draw(p);
        });
    }

    public static Icon chevronRight(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D p = new Path2D.Float();
            p.moveTo(s * 0.38, s * 0.22);
            p.lineTo(s * 0.66, s * 0.50);
            p.lineTo(s * 0.38, s * 0.78);
            g2.draw(p);
        });
    }

    public static Icon statusDot(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 65));
            g2.fill(new Ellipse2D.Float(1f, 1f, s - 2f, s - 2f));
            g2.setColor(color);
            float pad = s * 0.24f;
            g2.fill(new Ellipse2D.Float(pad, pad, s - pad * 2f, s - pad * 2f));
        });
    }

    public static Icon refresh(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Arc2D.Float(s * 0.18f, s * 0.18f, s * 0.64f, s * 0.64f, 40, 290, Arc2D.OPEN));
            Path2D arrow = new Path2D.Float();
            arrow.moveTo(s * 0.68, s * 0.14);
            arrow.lineTo(s * 0.80, s * 0.30);
            arrow.lineTo(s * 0.60, s * 0.32);
            g2.draw(arrow);
        });
    }

    public static Icon search(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(s * 0.16f, s * 0.16f, s * 0.48f, s * 0.48f));
            g2.drawLine(Math.round(s * 0.58f), Math.round(s * 0.58f), Math.round(s * 0.84f), Math.round(s * 0.84f));
        });
    }

    public static Icon plus(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(s / 2, Math.round(s * 0.2f), s / 2, Math.round(s * 0.8f));
            g2.drawLine(Math.round(s * 0.2f), s / 2, Math.round(s * 0.8f), s / 2);
        });
    }

    public static Icon edit(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D p = new Path2D.Float();
            p.moveTo(s * 0.20, s * 0.80);
            p.lineTo(s * 0.26, s * 0.60);
            p.lineTo(s * 0.68, s * 0.18);
            p.lineTo(s * 0.82, s * 0.32);
            p.lineTo(s * 0.40, s * 0.74);
            p.closePath();
            g2.draw(p);
        });
    }

    public static Icon trash(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(Math.round(s * 0.20f), Math.round(s * 0.28f), Math.round(s * 0.80f), Math.round(s * 0.28f));
            g2.draw(new RoundRectangle2D.Float(s * 0.38f, s * 0.16f, s * 0.24f, s * 0.12f, 2, 2));
            Path2D body = new Path2D.Float();
            body.moveTo(s * 0.26, s * 0.28);
            body.lineTo(s * 0.32, s * 0.84);
            body.lineTo(s * 0.68, s * 0.84);
            body.lineTo(s * 0.74, s * 0.28);
            g2.draw(body);
        });
    }

    public static Icon checkCircle(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(s * 0.12f, s * 0.12f, s * 0.76f, s * 0.76f));
            Path2D check = new Path2D.Float();
            check.moveTo(s * 0.30, s * 0.52);
            check.lineTo(s * 0.45, s * 0.66);
            check.lineTo(s * 0.70, s * 0.36);
            g2.draw(check);
        });
    }

    public static Icon clock(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(s * 0.12f, s * 0.12f, s * 0.76f, s * 0.76f));
            Path2D hands = new Path2D.Float();
            hands.moveTo(s * 0.50, s * 0.28);
            hands.lineTo(s * 0.50, s * 0.52);
            hands.lineTo(s * 0.66, s * 0.62);
            g2.draw(hands);
        });
    }

    public static Icon users(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(s * 0.30f, s * 0.18f, s * 0.34f, s * 0.34f));
            g2.draw(new Arc2D.Float(s * 0.16f, s * 0.56f, s * 0.64f, s * 0.44f, 0, 180, Arc2D.OPEN));
        });
    }

    public static Icon userCog(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new Ellipse2D.Float(s * 0.24f, s * 0.18f, s * 0.32f, s * 0.32f));
            g2.draw(new Arc2D.Float(s * 0.14f, s * 0.56f, s * 0.52f, s * 0.38f, 15, 165, Arc2D.OPEN));
            g2.draw(new Ellipse2D.Float(s * 0.66f, s * 0.58f, s * 0.22f, s * 0.22f));
        });
    }

    public static Icon syringe(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(Math.round(s * 0.16f), Math.round(s * 0.84f), Math.round(s * 0.36f), Math.round(s * 0.64f));
            Path2D body = new Path2D.Float();
            body.moveTo(s * 0.32, s * 0.56);
            body.lineTo(s * 0.62, s * 0.26);
            body.lineTo(s * 0.74, s * 0.38);
            body.lineTo(s * 0.44, s * 0.68);
            body.closePath();
            g2.draw(body);
            g2.drawLine(Math.round(s * 0.68f), Math.round(s * 0.32f), Math.round(s * 0.82f), Math.round(s * 0.18f));
            g2.drawLine(Math.round(s * 0.74f), Math.round(s * 0.12f), Math.round(s * 0.88f), Math.round(s * 0.26f));
        });
    }

    public static Icon calendar(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new RoundRectangle2D.Float(s * 0.16f, s * 0.22f, s * 0.68f, s * 0.64f, 3, 3));
            g2.drawLine(Math.round(s * 0.16f), Math.round(s * 0.42f), Math.round(s * 0.84f), Math.round(s * 0.42f));
            g2.drawLine(Math.round(s * 0.34f), Math.round(s * 0.12f), Math.round(s * 0.34f), Math.round(s * 0.28f));
            g2.drawLine(Math.round(s * 0.66f), Math.round(s * 0.12f), Math.round(s * 0.66f), Math.round(s * 0.28f));
        });
    }

    public static Icon chart(Color color, int size) {
        return create(size, color, (g2, s) -> {
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(Math.round(s * 0.16f), Math.round(s * 0.84f), Math.round(s * 0.86f), Math.round(s * 0.84f));
            g2.drawLine(Math.round(s * 0.28f), Math.round(s * 0.82f), Math.round(s * 0.28f), Math.round(s * 0.52f));
            g2.drawLine(Math.round(s * 0.50f), Math.round(s * 0.82f), Math.round(s * 0.50f), Math.round(s * 0.24f));
            g2.drawLine(Math.round(s * 0.72f), Math.round(s * 0.82f), Math.round(s * 0.72f), Math.round(s * 0.40f));
        });
    }

    private static Icon create(int size, Color color, BiConsumer<Graphics2D, Integer> painter) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.translate(x, y);
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                    g2.setColor(color);
                    painter.accept(g2, size);
                } finally {
                    g2.dispose();
                }
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }
}
