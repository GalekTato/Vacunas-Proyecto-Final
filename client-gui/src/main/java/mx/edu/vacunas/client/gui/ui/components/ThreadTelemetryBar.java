package mx.edu.vacunas.client.gui.ui.components;

import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.common.protocol.ExecutionMetadata;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.*;
import java.util.List;

/**
 * Barra inferior de telemetría con chips rectangulares redondeados (arc=10) y espaciado uniforme.
 */
public class ThreadTelemetryBar extends JPanel {

    private final BadgeChip connectionBadge;
    private final BadgeChip clientThreadBadge;
    private final BadgeChip workersBadge;
    private final BadgeChip lockBadge;
    private final BadgeChip latencyBadge;
    private final JLabel messageLabel;

    public ThreadTelemetryBar() {
        setLayout(new BorderLayout(14, 4));
        setOpaque(true);

        JPanel chipsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        chipsPanel.setOpaque(false);

        connectionBadge = new BadgeChip(
                "Desconectado", CatppuccinPalette::red, true, 10, c -> VectorIcons.statusDot(c, 12));
        clientThreadBadge = new BadgeChip("Hilo Cliente: -", CatppuccinPalette::sapphire, true, 10, null);
        workersBadge = new BadgeChip("Hilos Internos: -", CatppuccinPalette::blue, true, 10, null);
        lockBadge = new BadgeChip("Candado: -", CatppuccinPalette::green, true, 10, null);
        latencyBadge = new BadgeChip("Seq #- | 0 ms", CatppuccinPalette::teal, true, 10, null);

        chipsPanel.add(connectionBadge);
        chipsPanel.add(clientThreadBadge);
        chipsPanel.add(workersBadge);
        chipsPanel.add(lockBadge);
        chipsPanel.add(latencyBadge);

        messageLabel = new JLabel("Listo");
        messageLabel.setFont(ThemeManager.uiFont().deriveFont(12f));

        add(chipsPanel, BorderLayout.CENTER);
        add(messageLabel, BorderLayout.EAST);

        applyPalette(ThemeManager.palette());
        ThemeManager.addListener((mode, palette) -> applyPalette(palette));
    }

    public final void applyPalette(CatppuccinPalette p) {
        setBackground(ThemeManager.color(p.crust()));
        setBorder(new CompoundBorder(
                new MatteBorder(1, 0, 0, 0, ThemeManager.color(p.surface1())),
                new EmptyBorder(5, 14, 5, 14)));
        messageLabel.setForeground(ThemeManager.color(p.subtext0()));
    }

    public void setConnectionStatus(boolean connected, String endpoint) {
        if (connected) {
            connectionBadge.setText("TCP " + endpoint);
            connectionBadge.setAccent(CatppuccinPalette::green);
        } else {
            connectionBadge.setText("Desconectado (" + endpoint + ")");
            connectionBadge.setAccent(CatppuccinPalette::red);
        }
    }

    public void setBusy(String text) {
        messageLabel.setText(text);
        messageLabel.setForeground(ThemeManager.color(ThemeManager.palette().yellow()));
    }

    public void setStatusMessage(String text, boolean isError) {
        messageLabel.setText(text);
        CatppuccinPalette p = ThemeManager.palette();
        messageLabel.setForeground(ThemeManager.color(isError ? p.red() : p.subtext0()));
    }

    public void updateFromResult(ServiceResult<?> result, String summaryText) {
        ExecutionMetadata meta = result.meta();
        if (meta != null) {
            clientThreadBadge.setText("Cliente: " + meta.clientHandlerThread());
            clientThreadBadge.setToolTipText("Hilo dedicado en servidor: " + meta.clientHandlerThread());

            List<String> workers = meta.workerThreads();
            String fullWorkers = workers.isEmpty() ? "ninguno" : String.join(", ", workers);
            String compactWorkers = compactWorkers(workers);
            workersBadge.setText("Workers (" + workers.size() + "): " + compactWorkers);
            workersBadge.setToolTipText("Hilos internos ejecutados: " + fullWorkers);

            boolean isWrite = "WRITE".equalsIgnoreCase(meta.lockMode());
            lockBadge.setText("Lock: " + meta.lockMode() + " (" + meta.partitions() + " part.)");
            lockBadge.setAccent(isWrite ? CatppuccinPalette::peach : CatppuccinPalette::green);

            latencyBadge.setText("Seq #" + result.sequence() + " | " + meta.durationMs() + " ms");
        }
        setStatusMessage(summaryText, false);
    }

    private static String compactWorkers(List<String> workers) {
        if (workers.isEmpty()) {
            return "-";
        }
        List<String> shortNames = workers.stream()
                .map(w -> w.replace("worker-pool-", "W").replaceAll("\\s*\\(id=\\d+\\)", ""))
                .toList();
        return String.join(", ", shortNames);
    }
}
