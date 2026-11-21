package mx.edu.vacunas.client.gui.ui.components;

import com.formdev.flatlaf.FlatClientProperties;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.GuiThemeListener;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableModel;
import java.awt.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Helpers de estilo FlatLaf (Sapphire / Peach) y ejecución asíncrona sin bloquear el Swing EDT.
 */
public final class GuiHelpers {

    private GuiHelpers() {
    }

    public static JButton createPrimaryButton(String text) {
        return createStyledActionButton(text, CatppuccinPalette::sapphire);
    }

    public static JButton createSecondaryAccentButton(String text) {
        return createStyledActionButton(text, CatppuccinPalette::peach);
    }

    public static JButton createDangerButton(String text) {
        return createStyledActionButton(text, CatppuccinPalette::red);
    }

    private static JButton createStyledActionButton(
            String text,
            java.util.function.Function<CatppuccinPalette, String> bgExtractor) {
        JButton btn = new JButton(text);
        btn.setFont(ThemeManager.uiBoldFont());
        btn.putClientProperty(FlatClientProperties.STYLE, "arc: 12");
        btn.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_ROUND_RECT);

        GuiThemeListener listener = (mode, p) -> {
            btn.setBackground(ThemeManager.color(bgExtractor.apply(p)));
            btn.setForeground(ThemeManager.color(mode == ThemeMode.LATTE ? p.base() : p.crust()));
        };
        listener.onThemeChanged(ThemeManager.currentMode(), ThemeManager.palette());
        ThemeManager.addListener(listener);
        return btn;
    }

    public static JTable createStyledTable(TableModel model) {
        JTable table = new JTable(model);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setFont(ThemeManager.uiBoldFont().deriveFont(12.5f));
        table.setFont(ThemeManager.uiFont().deriveFont(13f));
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setRowHeight(36);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(
                    JTable tbl, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, column);
                lbl.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                return lbl;
            }
        });
        return table;
    }

    public static <T> void runAsync(
            Component parent,
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            String busyMessage,
            Supplier<ServiceResult<T>> task,
            Consumer<ServiceResult<T>> onSuccess,
            String successSummary) {

        telemetryBar.setBusy(busyMessage);
        new SwingWorker<ServiceResult<T>, Void>() {
            @Override
            protected ServiceResult<T> doInBackground() {
                return task.get();
            }

            @Override
            protected void done() {
                try {
                    ServiceResult<T> result = get();
                    onSuccess.accept(result);
                    telemetryBar.updateFromResult(result, successSummary);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    String msg = cause.getMessage() != null ? cause.getMessage() : cause.toString();
                    if (service != null && !service.isConnected()) {
                        String host = service.host() != null ? service.host() : "-";
                        telemetryBar.setConnectionStatus(false, host + ":" + service.port());
                    }
                    telemetryBar.setStatusMessage(msg, true);
                    JOptionPane.showMessageDialog(parent, msg, "Aviso del Sistema", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }
}
