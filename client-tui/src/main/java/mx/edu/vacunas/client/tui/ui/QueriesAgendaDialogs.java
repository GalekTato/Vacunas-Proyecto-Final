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
 * Sección 4 TUI: Consultas y Agenda (Mes actual, Próximos 7 días, Intervalo de edades).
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
        panel.addComponent(new Button("2. Pacientes con vacuna programada en próximos 7 días",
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

        BasicWindow window = new BasicWindow("Vacuna Programada en Próximos 7 Días");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel filterRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        TextBox vaccineBox = new TextBox(new TerminalSize(18, 1), "influenza");
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label summaryLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Vacuna", "Fecha Programada");
        table.setPreferredSize(new TerminalSize(76, 10));

        Runnable runQuery = () -> {
            try {
                LocalDate date = FechaParser.parse(dateBox.getText());
                ServiceResult<UpcomingNext7DaysResponse> res = service.upcomingVaccineNext7Days(vaccineBox.getText(), date);
                onTelemetry.accept(res);
                UpcomingNext7DaysResponse data = res.data();

                table.getTableModel().clear();
                for (MonthlyPatientEntryDto item : data.items()) {
                    for (VacunaDto vac : item.vacunas()) {
                        table.getTableModel().addRow(item.nombre(), item.edad() + " años", vac.nombre(), vac.fecha());
                    }
                }
                summaryLabel.setText(String.format(
                        "Vacuna '%s' entre %s y %s -> %d pacientes",
                        data.vaccineName(), data.fromDate(), data.toDate(), data.totalMatched()));
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        filterRow.addComponent(new Label("Vacuna: "));
        filterRow.addComponent(vaccineBox);
        filterRow.addComponent(new Label(" Desde: "));
        filterRow.addComponent(dateBox);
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
                            p.nombre(),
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
