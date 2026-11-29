package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.dialogs.MessageDialog;
import com.googlecode.lanterna.gui2.dialogs.MessageDialogButton;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.protocol.ExecutionMetadata;
import mx.edu.vacunas.common.protocol.dto.PacienteDto;
import mx.edu.vacunas.common.protocol.dto.PatientNamesResponse;
import mx.edu.vacunas.common.protocol.dto.VacunaDto;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Utilidades visuales ASCII limpias, atajos de teclado, sugerencias en vivo y diálogos para Lanterna TUI.
 */
public final class TuiSupport {

    private static final List<String> COMMON_VACCINES = List.of(
            "bcg", "difteria", "hepatitis A", "hepatitis B", "hexavalente",
            "influenza", "meningococo B", "polio", "refuerzo DPT",
            "rotavirus", "sarampion", "tetanos", "triple viral", "tuberculosis", "varicela"
    );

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
        sb.append("Nombre: ").append(p.nombreVisible()).append('\n');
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

    public static String pickPatientWithSuggestions(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            String title,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {
        try {
            ServiceResult<PatientNamesResponse> res = service.listPatientNames();
            if (onTelemetry != null) {
                onTelemetry.accept(res);
            }
            return pickWithSuggestions(
                    gui,
                    title,
                    "Filtrar paciente (sin comas ni acentos):",
                    res.data().names(),
                    onToggleTheme);
        } catch (ClientException ex) {
            showError(gui, "Error obteniendo sugerencias", ex.getMessage());
            return null;
        }
    }

    public static String pickVaccineWithSuggestions(
            WindowBasedTextGUI gui,
            String title,
            Runnable onToggleTheme) {
        return pickWithSuggestions(
                gui,
                title,
                "Filtrar vacuna:",
                COMMON_VACCINES,
                onToggleTheme);
    }

    public static String pickWithSuggestions(
            WindowBasedTextGUI gui,
            String title,
            String promptLabel,
            List<String> candidates,
            Runnable onToggleTheme) {

        BasicWindow dialog = new BasicWindow(title);
        dialog.setHints(List.of(Window.Hint.CENTERED));

        final String[] chosen = {null};
        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        TextBox filterBox = new TextBox(new TerminalSize(44, 1));
        ActionListBox listBox = new ActionListBox(new TerminalSize(46, 9));

        Runnable refreshList = () -> {
            listBox.clearItems();
            String query = filterBox.getText();
            List<String> filtered = candidates.stream()
                    .map(item -> new Ranked(item, NombreFormato.rankMatch(item, query)))
                    .filter(r -> r.rank >= 0)
                    .sorted(Comparator.comparingInt((Ranked r) -> r.rank)
                            .thenComparing(r -> r.value, String.CASE_INSENSITIVE_ORDER))
                    .map(r -> r.value)
                    .toList();
            for (String item : filtered) {
                listBox.addItem(item, () -> {
                    chosen[0] = item;
                    dialog.close();
                });
            }
        };

        filterBox.setTextChangeListener((newText, changedByUser) -> refreshList.run());
        refreshList.run();

        root.addComponent(new Label(promptLabel));
        root.addComponent(filterBox);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(listBox);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(new Button("Cancelar [Esc]", dialog::close));

        dialog.setComponent(root);
        attachGlobalHotkeys(dialog, onToggleTheme, dialog::close);
        gui.addWindowAndWait(dialog);
        return chosen[0];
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

    private record Ranked(String value, int rank) {
    }
}
