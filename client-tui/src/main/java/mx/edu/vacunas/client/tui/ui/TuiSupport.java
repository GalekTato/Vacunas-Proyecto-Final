package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.dialogs.MessageDialog;
import com.googlecode.lanterna.gui2.dialogs.MessageDialogButton;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import mx.edu.vacunas.common.protocol.ExecutionMetadata;
import mx.edu.vacunas.common.protocol.dto.PacienteDto;
import mx.edu.vacunas.common.protocol.dto.VacunaDto;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Utilidades visuales ASCII limpias, atajos de teclado y diálogos comunes para Lanterna TUI.
 */
public final class TuiSupport {

    private TuiSupport() {
    }

    public static String formatTelemetry(ExecutionMetadata meta, long sequence) {
        if (meta == null) {
            return "Sin operaciones ejecutadas.";
        }
        String workers = meta.workerThreads().isEmpty()
                ? "ninguno"
                : String.join(", ", meta.workerThreads());
        return String.format(
                "Cliente: %s | Workers (%d): [%s] | Lock: %s | Seq #%d | %d ms",
                meta.clientHandlerThread(),
                meta.workerThreads().size(),
                workers,
                meta.lockMode(),
                sequence,
                meta.durationMs());
    }

    public static void showError(WindowBasedTextGUI gui, String title, String message) {
        MessageDialog.showMessageDialog(gui, title, message == null ? "Error desconocido" : message, MessageDialogButton.OK);
    }

    public static void showInfo(WindowBasedTextGUI gui, String title, String message) {
        MessageDialog.showMessageDialog(gui, title, message, MessageDialogButton.OK);
    }

    public static boolean showConfirm(WindowBasedTextGUI gui, String title, String message) {
        MessageDialogButton res = MessageDialog.showMessageDialog(
                gui, title, message, MessageDialogButton.Yes, MessageDialogButton.No);
        return res == MessageDialogButton.Yes;
    }

    public static void showPatientDetail(WindowBasedTextGUI gui, PacienteDto p, Integer edad) {
        StringBuilder sb = new StringBuilder();
        sb.append("Nombre: ").append(p.nombre()).append('\n');
        sb.append("Fecha de nacimiento: ").append(p.fechaNacimiento());
        if (edad != null) {
            sb.append(" (").append(edad).append(" años)");
        }
        sb.append("\n\nVacunas Aplicadas (").append(p.aplicadas().size()).append("):\n");
        if (p.aplicadas().isEmpty()) {
            sb.append("  - Ninguna\n");
        } else {
            for (VacunaDto v : p.aplicadas()) {
                sb.append("  * ").append(v.nombre()).append(" | ").append(v.fecha()).append('\n');
            }
        }
        sb.append("\nVacunas Próximas (").append(p.proximas().size()).append("):\n");
        if (p.proximas().isEmpty()) {
            sb.append("  - Ninguna\n");
        } else {
            for (VacunaDto v : p.proximas()) {
                sb.append("  * ").append(v.nombre()).append(" | ").append(v.fecha()).append('\n');
            }
        }
        MessageDialog.showMessageDialog(gui, "Expediente del Paciente", sb.toString(), MessageDialogButton.OK);
    }

    public static void attachGlobalHotkeys(
            BasicWindow window,
            Runnable onToggleTheme,
            Runnable onClose) {
        window.addWindowListener(new WindowListenerAdapter() {
            @Override
            public void onUnhandledInput(Window basePane, KeyStroke keyStroke, AtomicBoolean hasBeenHandled) {
                if (keyStroke.getKeyType() == KeyType.F2 && onToggleTheme != null) {
                    onToggleTheme.run();
                    hasBeenHandled.set(true);
                } else if (keyStroke.getKeyType() == KeyType.Escape && onClose != null) {
                    onClose.run();
                    hasBeenHandled.set(true);
                }
            }
        });
    }

    public static Panel spacedHorizontalButtons(Button... buttons) {
        Panel bar = new Panel(new LinearLayout(Direction.HORIZONTAL));
        for (int i = 0; i < buttons.length; i++) {
            bar.addComponent(buttons[i]);
            if (i < buttons.length - 1) {
                bar.addComponent(new EmptySpace(new TerminalSize(1, 1)));
            }
        }
        return bar;
    }
}
