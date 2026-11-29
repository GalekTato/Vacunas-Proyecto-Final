package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.table.Table;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.dto.*;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sección 3 TUI: Gestión de Vacunas (Aplicada, Próxima, Modificar o Eliminar).
 */
public final class VaccineManagementDialogs {

    private VaccineManagementDialogs() {
    }

    public static void showMenu(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow menuWin = new BasicWindow("Gestión de Vacunas");
        menuWin.setHints(List.of(Window.Hint.CENTERED));

        Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
        panel.addComponent(new Button("1. Registrar aplicación de vacuna",
                () -> showRegisterVaccine(gui, service, workDate, true, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("2. Agregar vacuna próxima a realizarse",
                () -> showRegisterVaccine(gui, service, workDate, false, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("3. Modificar o eliminar una vacuna de un paciente",
                () -> showModifyOrDeleteVaccine(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        panel.addComponent(new Button("Volver [Esc]", menuWin::close));

        menuWin.setComponent(panel);
        TuiSupport.attachGlobalHotkeys(menuWin, onToggleTheme, menuWin::close);
        gui.addWindowAndWait(menuWin);
    }

    private static void showRegisterVaccine(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            boolean isApplied,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow(isApplied ? "Registrar Vacuna Aplicada" : "Agregar Vacuna Próxima");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel form = new Panel(new GridLayout(2));
        TextBox pacienteBox = new TextBox(new TerminalSize(32, 1));
        TextBox vacunaBox = new TextBox(new TerminalSize(24, 1));
        TextBox fechaBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(workDate));
        CheckBox removeCheck = new CheckBox("Si existe en próximas, retirarla automáticamente");
        removeCheck.setChecked(true);

        form.addComponent(new Label("Paciente (sin comas ni acentos):"));
        form.addComponent(pacienteBox);
        form.addComponent(new Label("Nombre de la vacuna:"));
        form.addComponent(vacunaBox);
        form.addComponent(new Label("Fecha (DD/MM/AAAA):"));
        form.addComponent(fechaBox);
        if (isApplied) {
            form.addComponent(new Label("Actualizar próximas:"));
            form.addComponent(removeCheck);
        }

        Button suggestPacBtn = new Button("Sugerir Paciente", () -> {
            String picked = TuiSupport.pickPatientWithSuggestions(
                    gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
            if (picked != null) {
                pacienteBox.setText(picked);
            }
        });
        Button suggestVacBtn = new Button("Sugerir Vacuna", () -> {
            String picked = TuiSupport.pickVaccineWithSuggestions(gui, "Elegir Vacuna", onToggleTheme);
            if (picked != null) {
                vacunaBox.setText(picked);
            }
        });

        Button saveBtn = new Button("Guardar", () -> {
            try {
                FechaParser.parse(fechaBox.getText());
                RegisterVaccineRequest req = new RegisterVaccineRequest(
                        pacienteBox.getText(),
                        vacunaBox.getText(),
                        fechaBox.getText().trim(),
                        isApplied && removeCheck.isChecked());
                ServiceResult<RegisterVaccineResponse> res = isApplied
                        ? service.registerAppliedVaccine(req)
                        : service.addUpcomingVaccine(req);
                onTelemetry.accept(res);
                TuiSupport.showInfo(gui, "Vacuna Guardada",
                        "Expediente actualizado: " + res.data().paciente().nombreVisible()
                                + (res.data().removedFromUpcoming() ? "\n(Se retiró de vacunas próximas)" : ""));
                window.close();
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        });

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.addComponent(form);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(suggestPacBtn, suggestVacBtn, saveBtn, new Button("Cancelar [Esc]", window::close)));
        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    private static void showModifyOrDeleteVaccine(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Modificar o Eliminar Vacuna");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        TextBox patientBox = new TextBox(new TerminalSize(28, 1));
        Table<String> table = new Table<>("Tipo", "#", "Vacuna", "Fecha");
        table.setPreferredSize(new TerminalSize(64, 10));

        record EntryRef(TipoVacuna tipo, int index, VacunaDto dto) {
        }
        final List<EntryRef> refs = new java.util.ArrayList<>();
        final String[] loadedName = {null};

        Runnable loadPatient = () -> {
            try {
                ServiceResult<PatientDetailResponse> res = service.getPatientDetail(patientBox.getText(), workDate);
                onTelemetry.accept(res);
                PacienteDto p = res.data().paciente();
                loadedName[0] = p.nombre();
                refs.clear();
                table.getTableModel().clear();
                for (int i = 0; i < p.aplicadas().size(); i++) {
                    VacunaDto v = p.aplicadas().get(i);
                    refs.add(new EntryRef(TipoVacuna.APLICADA, i, v));
                    table.getTableModel().addRow("APLICADA", String.valueOf(i + 1), v.nombre(), v.fecha());
                }
                for (int i = 0; i < p.proximas().size(); i++) {
                    VacunaDto v = p.proximas().get(i);
                    refs.add(new EntryRef(TipoVacuna.PROXIMA, i, v));
                    table.getTableModel().addRow("PROXIMA", String.valueOf(i + 1), v.nombre(), v.fecha());
                }
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        table.setSelectAction(() -> {
            int row = table.getSelectedRow();
            if (row < 0 || row >= refs.size() || loadedName[0] == null) {
                return;
            }
            EntryRef ref = refs.get(row);
            showVaccineEditModal(gui, service, loadedName[0], ref.tipo(), ref.index(), ref.dto(), onToggleTheme, onTelemetry);
            loadPatient.run();
        });

        Panel top = new Panel(new LinearLayout(Direction.HORIZONTAL));
        top.addComponent(new Label("Paciente: "));
        top.addComponent(patientBox);
        top.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        top.addComponent(new Button("Sugerir", () -> {
            String picked = TuiSupport.pickPatientWithSuggestions(
                    gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
            if (picked != null) {
                patientBox.setText(picked);
                loadPatient.run();
            }
        }));
        top.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        top.addComponent(new Button("Cargar", loadPatient));

        root.addComponent(top);
        root.addComponent(new Label("Presione Enter sobre una vacuna para modificar o eliminar:"));
        root.addComponent(table);
        root.addComponent(new Button("Cerrar [Esc]", window::close));

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        gui.addWindowAndWait(window);
    }

    private static void showVaccineEditModal(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            String patientName,
            TipoVacuna tipo,
            int index,
            VacunaDto dto,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow editWin = new BasicWindow("Editar Vacuna (" + tipo + " #" + (index + 1) + ")");
        editWin.setHints(List.of(Window.Hint.CENTERED));

        Panel form = new Panel(new GridLayout(2));
        TextBox nameBox = new TextBox(new TerminalSize(26, 1), dto.nombre());
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), dto.fecha());
        form.addComponent(new Label("Nombre vacuna:"));
        form.addComponent(nameBox);
        form.addComponent(new Label("Fecha (DD/MM/AAAA):"));
        form.addComponent(dateBox);

        Button updateBtn = new Button("Guardar Cambios", () -> {
            try {
                FechaParser.parse(dateBox.getText());
                ServiceResult<ModifyVaccineResponse> res = service.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                        patientName, tipo, index, VaccineAction.UPDATE, nameBox.getText(), dateBox.getText().trim()));
                onTelemetry.accept(res);
                TuiSupport.showInfo(gui, "Actualizada", "Vacuna modificada correctamente.");
                editWin.close();
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        });
        Button deleteBtn = new Button("Eliminar Vacuna", () -> {
            if (TuiSupport.showConfirm(gui, "Confirmar", "¿Eliminar '" + dto.nombre() + "' (" + dto.fecha() + ")?")) {
                try {
                    ServiceResult<ModifyVaccineResponse> res = service.modifyOrDeleteVaccine(new ModifyVaccineRequest(
                            patientName, tipo, index, VaccineAction.DELETE, null, null));
                    onTelemetry.accept(res);
                    TuiSupport.showInfo(gui, "Eliminada", "Vacuna eliminada del expediente.");
                    editWin.close();
                } catch (ClientException ex) {
                    TuiSupport.showError(gui, "Error", ex.getMessage());
                }
            }
        });

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.addComponent(form);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(updateBtn, deleteBtn, new Button("Cancelar [Esc]", editWin::close)));

        editWin.setComponent(root);
        TuiSupport.attachGlobalHotkeys(editWin, onToggleTheme, editWin::close);
        gui.addWindowAndWait(editWin);
    }
}
