package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.table.Table;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.protocol.dto.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sección 2 TUI: Gestión de Pacientes (Registrar, Modificar por nombre/nacimiento, Eliminar).
 */
public final class PatientManagementDialogs {

    private PatientManagementDialogs() {
    }

    public static void showMenu(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow menuWin = new BasicWindow("Gestión de Pacientes");
        menuWin.setHints(List.of(Window.Hint.CENTERED));

        Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
        panel.addComponent(new Button("1. Registrar nuevo paciente",
                () -> showAddPatient(gui, service, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("2. Modificar nombre o nacimiento (buscar por nombre o fecha)",
                () -> showSearchAndModify(gui, service, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("3. Eliminar un paciente",
                () -> showSearchAndDelete(gui, service, onToggleTheme, onTelemetry)));
        panel.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        panel.addComponent(new Button("Volver [Esc]", menuWin::close));

        menuWin.setComponent(panel);
        TuiSupport.attachGlobalHotkeys(menuWin, onToggleTheme, menuWin::close);
        gui.addWindowAndWait(menuWin);
    }

    public static void showAddPatient(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Registrar Nuevo Paciente");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel form = new Panel(new GridLayout(2));
        TextBox nombresBox = new TextBox(new TerminalSize(26, 1));
        TextBox paternoBox = new TextBox(new TerminalSize(22, 1));
        TextBox maternoBox = new TextBox(new TerminalSize(22, 1));
        TextBox nacimientoBox = new TextBox(new TerminalSize(14, 1), "15/05/2023");
        TextBox aplNombreBox = new TextBox(new TerminalSize(24, 1));
        TextBox aplFechaBox = new TextBox(new TerminalSize(14, 1));
        TextBox proxNombreBox = new TextBox(new TerminalSize(24, 1));
        TextBox proxFechaBox = new TextBox(new TerminalSize(14, 1));

        form.addComponent(new Label("Nombre(s):"));
        form.addComponent(nombresBox);
        form.addComponent(new Label("Primer apellido:"));
        form.addComponent(paternoBox);
        form.addComponent(new Label("Segundo apellido (opc.):"));
        form.addComponent(maternoBox);
        form.addComponent(new Label("Nacimiento (DD/MM/AAAA):"));
        form.addComponent(nacimientoBox);
        form.addComponent(new Label("Vacuna aplicada inicial (opc.):"));
        form.addComponent(aplNombreBox);
        form.addComponent(new Label("Fecha aplicada (opc.):"));
        form.addComponent(aplFechaBox);
        form.addComponent(new Label("Vacuna próxima inicial (opc.):"));
        form.addComponent(proxNombreBox);
        form.addComponent(new Label("Fecha próxima (opc.):"));
        form.addComponent(proxFechaBox);

        Button saveBtn = new Button("Registrar Paciente", () -> {
            try {
                String storageName = NombreFormato.toStorageName(
                        nombresBox.getText(), paternoBox.getText(), maternoBox.getText());
                FechaParser.parse(nacimientoBox.getText());
                List<VacunaDto> aplicadas = parseOptionalVaccine(aplNombreBox.getText(), aplFechaBox.getText(), "aplicada");
                List<VacunaDto> proximas = parseOptionalVaccine(proxNombreBox.getText(), proxFechaBox.getText(), "próxima");

                ServiceResult<AddPatientResponse> res = service.addPatient(new AddPatientRequest(
                        storageName,
                        nacimientoBox.getText().trim(),
                        aplicadas,
                        proximas));
                onTelemetry.accept(res);
                TuiSupport.showInfo(gui, "Paciente Registrado",
                        "Paciente '" + res.data().paciente().nombreVisible() + "' registrado correctamente.\n"
                                + "Total de pacientes: " + res.data().totalPatients());
                window.close();
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error al registrar", ex.getMessage());
            }
        });

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.addComponent(form);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(saveBtn, new Button("Cancelar [Esc]", window::close)));

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    public static void showSearchAndModify(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Modificar Paciente");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        ComboBox<String> modeBox = new ComboBox<>("Por Nombre", "Por Fecha de Nacimiento");
        TextBox queryBox = new TextBox(new TerminalSize(24, 1));
        Table<String> resultsTable = new Table<>("Nombre", "Nacimiento");
        resultsTable.setPreferredSize(new TerminalSize(58, 6));
        List<PacienteDto> matches = new ArrayList<>();

        Runnable doSearch = () -> {
            try {
                SearchCriteria criteria = modeBox.getSelectedIndex() == 1 ? SearchCriteria.BIRTH_DATE : SearchCriteria.NAME;
                ServiceResult<SearchResponse> res = service.searchPatients(queryBox.getText(), criteria);
                onTelemetry.accept(res);
                matches.clear();
                matches.addAll(res.data().items());
                resultsTable.getTableModel().clear();
                for (PacienteDto p : matches) {
                    resultsTable.getTableModel().addRow(p.nombreVisible(), p.fechaNacimiento());
                }
                if (matches.isEmpty()) {
                    TuiSupport.showInfo(gui, "Sin resultados", "No se encontraron pacientes con ese criterio.");
                }
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error de búsqueda", ex.getMessage());
            }
        };

        Panel searchRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        searchRow.addComponent(modeBox);
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(queryBox);
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(new Button("Sugerir", () -> {
            String picked = TuiSupport.pickPatientWithSuggestions(
                    gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
            if (picked != null) {
                modeBox.setSelectedIndex(0);
                queryBox.setText(picked);
                doSearch.run();
            }
        }));
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(new Button("Buscar", doSearch));

        resultsTable.setSelectAction(() -> {
            int row = resultsTable.getSelectedRow();
            if (row >= 0 && row < matches.size()) {
                showEditForm(gui, service, matches.get(row), onToggleTheme, onTelemetry);
                window.close();
            }
        });

        root.addComponent(searchRow);
        root.addComponent(new Label("Seleccione un paciente y presione Enter para editar:"));
        root.addComponent(resultsTable);
        root.addComponent(new Button("Cerrar [Esc]", window::close));

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    private static void showEditForm(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            PacienteDto paciente,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow formWin = new BasicWindow("Editar: " + paciente.nombreVisible());
        formWin.setHints(List.of(Window.Hint.CENTERED));

        NombreFormato.NameParts parts = NombreFormato.splitForForm(paciente.nombre());
        Panel form = new Panel(new GridLayout(2));
        TextBox nombresBox = new TextBox(new TerminalSize(26, 1), parts.nombres());
        TextBox paternoBox = new TextBox(new TerminalSize(22, 1), parts.primerApellido());
        TextBox maternoBox = new TextBox(new TerminalSize(22, 1), parts.segundoApellido());
        TextBox newBirthBox = new TextBox(new TerminalSize(14, 1), paciente.fechaNacimiento());
        form.addComponent(new Label("Nombre(s):"));
        form.addComponent(nombresBox);
        form.addComponent(new Label("Primer apellido:"));
        form.addComponent(paternoBox);
        form.addComponent(new Label("Segundo apellido (opc.):"));
        form.addComponent(maternoBox);
        form.addComponent(new Label("Nueva fecha nacimiento (DD/MM/AAAA):"));
        form.addComponent(newBirthBox);

        Button saveBtn = new Button("Guardar Cambios", () -> {
            try {
                String storageName = NombreFormato.toStorageName(
                        nombresBox.getText(), paternoBox.getText(), maternoBox.getText());
                FechaParser.parse(newBirthBox.getText());
                ServiceResult<UpdatePatientResponse> res = service.updatePatient(new UpdatePatientRequest(
                        paciente.nombre(),
                        storageName,
                        newBirthBox.getText().trim()));
                onTelemetry.accept(res);
                TuiSupport.showInfo(gui, "Paciente Actualizado",
                        "Registro actualizado conservando su posición en pacientes.txt.");
                formWin.close();
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error al actualizar", ex.getMessage());
            }
        });

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.addComponent(form);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(saveBtn, new Button("Cancelar [Esc]", formWin::close)));
        formWin.setComponent(root);
        TuiSupport.attachGlobalHotkeys(formWin, onToggleTheme, formWin::close);
        gui.addWindowAndWait(formWin);
    }

    public static void showSearchAndDelete(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Eliminar Paciente");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        ComboBox<String> modeBox = new ComboBox<>("Por Nombre", "Por Fecha de Nacimiento");
        TextBox queryBox = new TextBox(new TerminalSize(24, 1));
        Table<String> resultsTable = new Table<>("Nombre", "Nacimiento", "Vacunas");
        resultsTable.setPreferredSize(new TerminalSize(62, 6));
        List<PacienteDto> matches = new ArrayList<>();

        Runnable doSearch = () -> {
            try {
                SearchCriteria criteria = modeBox.getSelectedIndex() == 1 ? SearchCriteria.BIRTH_DATE : SearchCriteria.NAME;
                ServiceResult<SearchResponse> res = service.searchPatients(queryBox.getText(), criteria);
                onTelemetry.accept(res);
                matches.clear();
                matches.addAll(res.data().items());
                resultsTable.getTableModel().clear();
                for (PacienteDto p : matches) {
                    resultsTable.getTableModel().addRow(
                            p.nombreVisible(),
                            p.fechaNacimiento(),
                            (p.aplicadas().size() + p.proximas().size()) + " reg.");
                }
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error de búsqueda", ex.getMessage());
            }
        };

        Panel searchRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        searchRow.addComponent(modeBox);
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(queryBox);
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(new Button("Sugerir", () -> {
            String picked = TuiSupport.pickPatientWithSuggestions(
                    gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
            if (picked != null) {
                modeBox.setSelectedIndex(0);
                queryBox.setText(picked);
                doSearch.run();
            }
        }));
        searchRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        searchRow.addComponent(new Button("Buscar", doSearch));

        resultsTable.setSelectAction(() -> {
            int row = resultsTable.getSelectedRow();
            if (row >= 0 && row < matches.size()) {
                PacienteDto p = matches.get(row);
                if (TuiSupport.showConfirm(gui, "Confirmar Eliminación",
                        "¿Eliminar permanentemente el expediente de '" + p.nombreVisible() + "'?")) {
                    try {
                        ServiceResult<DeletePatientResponse> res = service.deletePatient(p.nombreVisible());
                        onTelemetry.accept(res);
                        TuiSupport.showInfo(gui, "Paciente Eliminado",
                                "Eliminado: " + res.data().deletedPaciente().nombreVisible()
                                        + "\nRestantes: " + res.data().totalPatients());
                        window.close();
                    } catch (ClientException ex) {
                        TuiSupport.showError(gui, "Error al eliminar", ex.getMessage());
                    }
                }
            }
        });

        root.addComponent(searchRow);
        root.addComponent(new Label("Seleccione un paciente y presione Enter para eliminar:"));
        root.addComponent(resultsTable);
        root.addComponent(new Button("Cerrar [Esc]", window::close));

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    private static List<VacunaDto> parseOptionalVaccine(String name, String date, String label) {
        boolean hasName = name != null && !name.isBlank();
        boolean hasDate = date != null && !date.isBlank();
        if (!hasName && !hasDate) {
            return List.of();
        }
        if (!hasName || !hasDate) {
            throw new IllegalArgumentException("Si ingresas vacuna " + label + ", completa nombre y fecha");
        }
        FechaParser.parse(date);
        return List.of(new VacunaDto(name.trim(), date.trim()));
    }
}
