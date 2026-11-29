package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.gui2.table.Table;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.dto.*;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sección 4 TUI: Consultas y Agenda (Mes actual, Agenda flexible de próximas, Intervalo de edades).
 */
public final class QueriesAgendaDialogs {

    private QueriesAgendaDialogs() {
    }

    public static void showMenu(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow menuWin = new BasicWindow("Consultas y Agenda Clínica");
        menuWin.setHints(List.of(Window.Hint.CENTERED));

        Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
        panel.addComponent(new Button("1. Pacientes con vacunas aplicadas en el mes actual",
                () -> showAppliedCurrentMonth(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("2. Agenda de vacunas próximas (por fecha, paciente o vacuna)",
                () -> showUpcomingNext7Days(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("3. Buscar pacientes por intervalo de edades",
                () -> showAgeRange(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        panel.addComponent(new Button("Volver [Esc]", menuWin::close));

        menuWin.setComponent(panel);
        TuiSupport.attachGlobalHotkeys(menuWin, onToggleTheme, menuWin::close);
        gui.addWindowAndWait(menuWin);
    }

    public static void showAppliedCurrentMonth(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate initialWorkDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Vacunas Aplicadas en el Mes Actual");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel filterRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        TextBox dateInput = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label summaryLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Vacuna", "Fecha Aplicada");
        table.setPreferredSize(new TerminalSize(76, 10));

        Runnable runQuery = () -> {
            try {
                LocalDate parsedDate = FechaParser.parse(dateInput.getText());
                ServiceResult<MonthlyVaccinesResponse> res = service.appliedVaccinesCurrentMonth(parsedDate);
                onTelemetry.accept(res);
                MonthlyVaccinesResponse data = res.data();

                table.getTableModel().clear();
                int doseCount = 0;
                for (MonthlyPatientEntryDto item : data.items()) {
                    for (VacunaDto vac : item.vacunas()) {
                        doseCount++;
                        table.getTableModel().addRow(
                                item.nombre(),
                                item.edad() + " años",
                                vac.nombre(),
                                vac.fecha());
                    }
                }
                summaryLabel.setText(String.format(
                        "Mes %02d/%04d - %d pacientes con %d dosis aplicadas",
                        data.month(), data.year(), data.totalMatched(), doseCount));
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        filterRow.addComponent(new Label("Fecha (DD/MM/AAAA): "));
        filterRow.addComponent(dateInput);
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Consultar", runQuery));
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Cerrar [Esc]", window::close));

        root.addComponent(filterRow);
        root.addComponent(summaryLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        runQuery.run();
        gui.addWindowAndWait(window);
    }

    public static void showUpcomingNext7Days(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate initialWorkDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Agenda de Vacunas Próximas");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel formRow = new Panel(new GridLayout(4));
        TextBox patientBox = new TextBox(new TerminalSize(22, 1));
        TextBox vaccineBox = new TextBox(new TerminalSize(18, 1));
        ComboBox<AgendaDateMode> modeBox = new ComboBox<>(AgendaDateMode.values());
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label summaryLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Vacuna", "Fecha Programada");
        table.setPreferredSize(new TerminalSize(76, 9));

        formRow.addComponent(new Label("Paciente (opc.):"));
        formRow.addComponent(patientBox);
        formRow.addComponent(new Label("Vacuna (opc.):"));
        formRow.addComponent(vaccineBox);
        formRow.addComponent(new Label("Modo fecha:"));
        formRow.addComponent(modeBox);
        formRow.addComponent(new Label("Fecha:"));
        formRow.addComponent(dateBox);

        Runnable runQuery = () -> {
            try {
                String patient = patientBox.getText() == null ? "" : patientBox.getText().trim();
                String vaccine = vaccineBox.getText() == null ? "" : vaccineBox.getText().trim();
                AgendaDateMode mode = modeBox.getSelectedItem();
                if (mode == null) {
                    mode = AgendaDateMode.NEXT_7_DAYS;
                }
                String formattedDate = null;
                if (mode != AgendaDateMode.ANY_DATE) {
                    formattedDate = FechaParser.format(FechaParser.parse(dateBox.getText()));
                } else if (!dateBox.getText().isBlank() && FechaParser.isValid(dateBox.getText())) {
                    formattedDate = FechaParser.format(FechaParser.parse(dateBox.getText()));
                }
                if (patient.isEmpty() && vaccine.isEmpty() && mode == AgendaDateMode.ANY_DATE) {
                    throw new IllegalArgumentException(
                            "Ingresa al menos una fecha, un paciente o una vacuna.");
                }

                ServiceResult<UpcomingNext7DaysResponse> res = service.searchAgenda(new UpcomingNext7DaysRequest(
                        patient.isEmpty() ? null : patient,
                        vaccine.isEmpty() ? null : vaccine,
                        formattedDate,
                        mode));
                onTelemetry.accept(res);
                UpcomingNext7DaysResponse data = res.data();

                table.getTableModel().clear();
                for (MonthlyPatientEntryDto item : data.items()) {
                    for (VacunaDto vac : item.vacunas()) {
                        table.getTableModel().addRow(item.nombre(), item.edad() + " años", vac.nombre(), vac.fecha());
                    }
                }
                String rangeDesc = switch (data.dateMode()) {
                    case ANY_DATE -> "todas las fechas";
                    case EXACT_DATE -> "fecha " + data.fromDate();
                    case NEXT_7_DAYS -> data.fromDate() + " .. " + data.toDate();
                };
                summaryLabel.setText(String.format(
                        "%d pacientes (%d dosis) | %s",
                        data.totalMatched(), data.totalDoses(), rangeDesc));
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error en Agenda", ex.getMessage());
            }
        };

        Panel actionRow = TuiSupport.spacedHorizontalButtons(
                new Button("Sugerir Pac.", () -> {
                    String picked = TuiSupport.pickPatientWithSuggestions(
                            gui, service, "Elegir Paciente", onToggleTheme, onTelemetry);
                    if (picked != null) {
                        patientBox.setText(picked);
                    }
                }),
                new Button("Sugerir Vac.", () -> {
                    String picked = TuiSupport.pickVaccineWithSuggestions(gui, "Elegir Vacuna", onToggleTheme);
                    if (picked != null) {
                        vaccineBox.setText(picked);
                    }
                }),
                new Button("Consultar", runQuery),
                new Button("Limpiar", () -> {
                    patientBox.setText("");
                    vaccineBox.setText("");
                    modeBox.setSelectedIndex(0);
                    runQuery.run();
                }),
                new Button("Cerrar [Esc]", window::close));

        root.addComponent(formRow);
        root.addComponent(actionRow);
        root.addComponent(summaryLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        runQuery.run();
        gui.addWindowAndWait(window);
    }

    public static void showAgeRange(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate initialWorkDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Buscar Pacientes por Intervalo de Edades");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel filterRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        TextBox minBox = new TextBox(new TerminalSize(4, 1), "0");
        TextBox maxBox = new TextBox(new TerminalSize(4, 1), "5");
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label summaryLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Nacimiento", "Apl.", "Próx.");
        table.setPreferredSize(new TerminalSize(76, 10));

        Runnable runQuery = () -> {
            try {
                int min = Integer.parseInt(minBox.getText().trim());
                int max = Integer.parseInt(maxBox.getText().trim());
                LocalDate date = FechaParser.parse(dateBox.getText());
                ServiceResult<AgeRangeResponse> res = service.findByAgeRange(min, max, date);
                onTelemetry.accept(res);
                AgeRangeResponse data = res.data();

                table.getTableModel().clear();
                for (PatientWithAgeDto item : data.items()) {
                    PacienteDto p = item.paciente();
                    table.getTableModel().addRow(
                            p.nombreVisible(),
                            item.edad() + " años",
                            p.fechaNacimiento(),
                            String.valueOf(p.aplicadas().size()),
                            String.valueOf(p.proximas().size()));
                }
                summaryLabel.setText(String.format(
                        "Edades %d..%d años (al %s) -> %d pacientes",
                        data.minAge(), data.maxAge(), data.workDate(), data.totalMatched()));
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        filterRow.addComponent(new Label("Mín: "));
        filterRow.addComponent(minBox);
        filterRow.addComponent(new Label(" Máx: "));
        filterRow.addComponent(maxBox);
        filterRow.addComponent(new Label(" Fecha: "));
        filterRow.addComponent(dateBox);
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Buscar", runQuery));
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Cerrar [Esc]", window::close));

        root.addComponent(filterRow);
        root.addComponent(summaryLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        runQuery.run();
        gui.addWindowAndWait(window);
    }
}
