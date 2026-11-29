package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.table.Table;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.protocol.dto.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Sección 1 TUI: Directorio de Pacientes (Solo nombres, Completo 5 en 5, Consulta detallada).
 */
public final class DirectoryDialogs {

    private DirectoryDialogs() {
    }

    public static void showMenu(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow menuWin = new BasicWindow("Directorio de Pacientes");
        menuWin.setHints(List.of(Window.Hint.CENTERED));

        Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
        panel.addComponent(new Button("1. Listado alfabético de solo nombres",
                () -> showNamesList(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("2. Listado alfabético completo (paginado 5 en 5)",
                () -> showPaginatedFull(gui, service, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("3. Consulta detallada de un paciente específico",
                () -> showPatientDetailPrompt(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        panel.addComponent(new Button("Volver [Esc]", menuWin::close));

        menuWin.setComponent(panel);
        TuiSupport.attachGlobalHotkeys(menuWin, onToggleTheme, menuWin::close);
        gui.addWindowAndWait(menuWin);
    }

    public static void showNamesList(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Listado Alfabético de Nombres");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Label infoLabel = new Label("Cargando...");
        Table<String> table = new Table<>("#", "Nombre del Paciente");
        table.setPreferredSize(new TerminalSize(60, 12));

        try {
            ServiceResult<PatientNamesResponse> res = service.listPatientNames();
            onTelemetry.accept(res);
            List<String> names = res.data().names();
            infoLabel.setText("Total: " + res.data().totalPatients() + " pacientes (Enter para ver expediente)");
            for (int i = 0; i < names.size(); i++) {
                table.getTableModel().addRow(String.valueOf(i + 1), names.get(i));
            }
            table.setSelectAction(() -> {
                int row = table.getSelectedRow();
                if (row >= 0 && row < names.size()) {
                    try {
                        ServiceResult<PatientDetailResponse> detail = service.getPatientDetail(names.get(row), workDate);
                        onTelemetry.accept(detail);
                        TuiSupport.showPatientDetail(gui, detail.data().paciente(), detail.data().edad());
                    } catch (ClientException ex) {
                        TuiSupport.showError(gui, "Error", ex.getMessage());
                    }
                }
            });
        } catch (ClientException ex) {
            TuiSupport.showError(gui, "Error en Directorio", ex.getMessage());
            return;
        }

        root.addComponent(infoLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);
        root.addComponent(new Button("Cerrar [Esc]", window::close));
        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    public static void showPaginatedFull(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Directorio Completo (5 en 5)");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Label infoLabel = new Label("Cargando...");
        Table<String> table = new Table<>("#", "Nombre", "Nacimiento", "Aplicadas", "Próximas");
        table.setPreferredSize(new TerminalSize(78, 8));
        Label hintLabel = new Label("Enter: ver expediente | P: Anterior | N: Siguiente | F2: Tema | Esc: Volver");

        final int[] currentPage = {1};
        final int[] totalPages = {1};
        final List<PacienteDto> currentItems = new ArrayList<>();

        Runnable loadPage = () -> {
            try {
                ServiceResult<PaginatedPatientsResponse> res = service.listPatientsPaginated(currentPage[0], 5);
                onTelemetry.accept(res);
                PaginatedPatientsResponse data = res.data();
                currentPage[0] = data.page();
                totalPages[0] = Math.max(1, data.totalPages());

                currentItems.clear();
                currentItems.addAll(data.items());

                table.getTableModel().clear();
                int startIndex = (data.page() - 1) * data.pageSize();
                for (int i = 0; i < data.items().size(); i++) {
                    PacienteDto p = data.items().get(i);
                    table.getTableModel().addRow(
                            String.valueOf(startIndex + i + 1),
                            p.nombreVisible(),
                            p.fechaNacimiento(),
                            String.valueOf(p.aplicadas().size()),
                            String.valueOf(p.proximas().size()));
                }

                if (data.totalPatients() == 0) {
                    infoLabel.setText("No hay pacientes registrados.");
                } else {
                    int endIndex = startIndex + data.items().size();
                    infoLabel.setText(String.format(
                            "Página %d de %d - Mostrando %d-%d de %d pacientes",
                            data.page(), data.totalPages(), startIndex + 1, endIndex, data.totalPatients()));
                }
            } catch (ClientException ex) {
                TuiSupport.showError(gui, "Error en Directorio", ex.getMessage());
            }
        };

        table.setSelectAction(() -> {
            int row = table.getSelectedRow();
            if (row >= 0 && row < currentItems.size()) {
                TuiSupport.showPatientDetail(gui, currentItems.get(row), null);
            }
        });

        Button prevBtn = new Button("< [P] Anterior", () -> {
            if (currentPage[0] > 1) {
                currentPage[0]--;
                loadPage.run();
            }
        });
        Button nextBtn = new Button("[N] Siguiente >", () -> {
            if (currentPage[0] < totalPages[0]) {
                currentPage[0]++;
                loadPage.run();
            }
        });
        Button detailBtn = new Button("Ver Expediente", () -> {
            int row = table.getSelectedRow();
            if (row >= 0 && row < currentItems.size()) {
                TuiSupport.showPatientDetail(gui, currentItems.get(row), null);
            }
        });
        Button closeBtn = new Button("Cerrar [Esc]", window::close);

        root.addComponent(infoLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(TuiSupport.spacedHorizontalButtons(prevBtn, nextBtn, detailBtn, closeBtn));
        root.addComponent(hintLabel);

        window.setComponent(root);
        window.addWindowListener(new WindowListenerAdapter() {
            @Override
            public void onUnhandledInput(Window basePane, KeyStroke keyStroke, AtomicBoolean hasBeenHandled) {
                if (keyStroke.getKeyType() == KeyType.F2) {
                    onToggleTheme.run();
                    hasBeenHandled.set(true);
                } else if (keyStroke.getKeyType() == KeyType.Escape) {
                    window.close();
                    hasBeenHandled.set(true);
                } else if (keyStroke.getKeyType() == KeyType.Character) {
                    char ch = Character.toLowerCase(keyStroke.getCharacter());
                    if (ch == 'p' && currentPage[0] > 1) {
                        currentPage[0]--;
                        loadPage.run();
                        hasBeenHandled.set(true);
                    } else if (ch == 'n' && currentPage[0] < totalPages[0]) {
                        currentPage[0]++;
                        loadPage.run();
                        hasBeenHandled.set(true);
                    }
                }
            }
        });

        loadPage.run();
        gui.addWindowAndWait(window);
    }

    public static void showPatientDetailPrompt(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Consulta Detallada de Paciente");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        TextBox nameBox = new TextBox(new TerminalSize(34, 1));
        root.addComponent(new Label("Nombre del paciente (sin comas ni acentos):"));
        root.addComponent(nameBox);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(
                new Button("Sugerencias...", () -> {
                    String picked = TuiSupport.pickPatientWithSuggestions(
                            gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
                    if (picked != null) {
                        nameBox.setText(picked);
                    }
                }),
                new Button("Consultar", () -> {
                    try {
                        ServiceResult<PatientDetailResponse> res = service.getPatientDetail(nameBox.getText(), workDate);
                        onTelemetry.accept(res);
                        TuiSupport.showPatientDetail(gui, res.data().paciente(), res.data().edad());
                    } catch (IllegalArgumentException | ClientException ex) {
                        TuiSupport.showError(gui, "Paciente no encontrado", ex.getMessage());
                    }
                }),
                new Button("Cerrar [Esc]", window::close)));

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }
}
