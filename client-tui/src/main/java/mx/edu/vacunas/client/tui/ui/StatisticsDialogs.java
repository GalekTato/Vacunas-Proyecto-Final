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
 * Sección 5 TUI: Estadísticas clínicas.
 */
public final class StatisticsDialogs {

    private StatisticsDialogs() {
    }

    public static void showMenu(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate workDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow menuWin = new BasicWindow("Estadísticas");
        menuWin.setHints(List.of(Window.Hint.CENTERED));

        Panel panel = new Panel(new LinearLayout(Direction.VERTICAL));
        panel.addComponent(new Button("1. Total de vacunas aplicadas en la última semana",
                () -> showAppliedLastWeek(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new Button("2. Total de una vacuna próxima a aplicarse el siguiente mes",
                () -> showNextMonthVaccine(gui, service, workDate, onToggleTheme, onTelemetry)));
        panel.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        panel.addComponent(new Button("Volver [Esc]", menuWin::close));

        menuWin.setComponent(panel);
        TuiSupport.attachGlobalHotkeys(menuWin, onToggleTheme, menuWin::close);
        gui.addWindowAndWait(menuWin);
    }

    private static void showAppliedLastWeek(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate initialWorkDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Estadística: Aplicadas Última Semana");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel filterRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label kpiLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Vacuna", "Fecha");
        table.setPreferredSize(new TerminalSize(76, 9));

        Runnable calc = () -> {
            try {
                LocalDate date = FechaParser.parse(dateBox.getText());
                ServiceResult<AppliedLastWeekStatsResponse> res = service.statsAppliedLastWeek(date);
                onTelemetry.accept(res);
                AppliedLastWeekStatsResponse data = res.data();
                kpiLabel.setText(String.format(
                        "TOTAL: %d dosis en %d pacientes (%s .. %s)",
                        data.totalVaccinesApplied(), data.totalPatients(), data.fromDate(), data.toDate()));
                table.getTableModel().clear();
                for (MonthlyPatientEntryDto item : data.breakdown()) {
                    for (VacunaDto v : item.vacunas()) {
                        table.getTableModel().addRow(item.nombre(), item.edad() + " años", v.nombre(), v.fecha());
                    }
                }
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        filterRow.addComponent(new Label("Fecha trabajo (DD/MM/AAAA): "));
        filterRow.addComponent(dateBox);
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Calcular", calc));
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Cerrar [Esc]", window::close));

        root.addComponent(filterRow);
        root.addComponent(kpiLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        calc.run();
        gui.addWindowAndWait(window);
    }

    private static void showNextMonthVaccine(
            WindowBasedTextGUI gui,
            VacunasClientService service,
            LocalDate initialWorkDate,
            Runnable onToggleTheme,
            Consumer<ServiceResult<?>> onTelemetry) {

        BasicWindow window = new BasicWindow("Estadística: Vacuna Próxima Siguiente Mes");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        Panel filterRow = new Panel(new LinearLayout(Direction.HORIZONTAL));
        TextBox vaccineBox = new TextBox(new TerminalSize(18, 1), "influenza");
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(initialWorkDate));
        Label kpiLabel = new Label(" ");
        Table<String> table = new Table<>("Paciente", "Edad", "Vacuna", "Fecha Programada");
        table.setPreferredSize(new TerminalSize(76, 9));

        Runnable calc = () -> {
            try {
                LocalDate date = FechaParser.parse(dateBox.getText());
                ServiceResult<NextMonthVaccineStatsResponse> res = service.statsUpcomingVaccineNextMonth(
                        vaccineBox.getText(), date);
                onTelemetry.accept(res);
                NextMonthVaccineStatsResponse data = res.data();
                kpiLabel.setText(String.format(
                        "TOTAL '%s' en %02d/%04d: %d dosis en %d pacientes",
                        data.vaccineName(), data.targetMonth(), data.targetYear(),
                        data.totalDosesScheduled(), data.totalPatients()));
                table.getTableModel().clear();
                for (MonthlyPatientEntryDto item : data.breakdown()) {
                    for (VacunaDto v : item.vacunas()) {
                        table.getTableModel().addRow(item.nombre(), item.edad() + " años", v.nombre(), v.fecha());
                    }
                }
            } catch (IllegalArgumentException | ClientException ex) {
                TuiSupport.showError(gui, "Error", ex.getMessage());
            }
        };

        filterRow.addComponent(new Label("Vacuna: "));
        filterRow.addComponent(vaccineBox);
        filterRow.addComponent(new Label(" Fecha: "));
        filterRow.addComponent(dateBox);
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Sugerir", () -> {
            String picked = TuiSupport.pickVaccineWithSuggestions(gui, "Elegir Vacuna", onToggleTheme);
            if (picked != null) {
                vaccineBox.setText(picked);
                calc.run();
            }
        }));
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Calcular", calc));
        filterRow.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        filterRow.addComponent(new Button("Cerrar [Esc]", window::close));

        root.addComponent(filterRow);
        root.addComponent(kpiLabel);
        root.addComponent(new Separator(Direction.HORIZONTAL));
        root.addComponent(table);

        window.setComponent(root);
        TuiSupport.attachGlobalHotkeys(window, onToggleTheme, window::close);
        calc.run();
        gui.addWindowAndWait(window);
    }
}
