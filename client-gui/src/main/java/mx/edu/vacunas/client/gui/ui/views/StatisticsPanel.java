package mx.edu.vacunas.client.gui.ui.views;

import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.AutoSuggestSupport;
import mx.edu.vacunas.client.gui.ui.components.GuiHelpers;
import mx.edu.vacunas.client.gui.ui.components.RoundedCardPanel;
import mx.edu.vacunas.client.gui.ui.components.SuggestionCatalog;
import mx.edu.vacunas.client.gui.ui.components.ThreadTelemetryBar;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;

/**
 * Sección 5: Estadísticas clínicas (Aplicadas última semana y Vacuna próxima en el siguiente mes).
 */
public class StatisticsPanel extends JPanel {

    private final VacunasClientService service;
    private final ThreadTelemetryBar telemetryBar;

    // Estadística 1: Aplicadas última semana
    private final JTextField lastWeekDateField;
    private final JLabel lastWeekKpiValue = new JLabel("0");
    private final JLabel lastWeekSubtitle = new JLabel("Ventana: -");
    private final DefaultTableModel lastWeekModel;

    // Estadística 2: Vacuna próxima siguiente mes
    private final JTextField nextMonthVaccineField = new JTextField("influenza", 16);
    private final JTextField nextMonthDateField;
    private final JLabel nextMonthKpiValue = new JLabel("0");
    private final JLabel nextMonthSubtitle = new JLabel("Mes objetivo: -");
    private final DefaultTableModel nextMonthModel;

    public StatisticsPanel(
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            SuggestionCatalog suggestionCatalog,
            LocalDate initialDate) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        String dateText = FechaParser.format(initialDate);
        this.lastWeekDateField = new JTextField(dateText, 11);
        this.nextMonthDateField = new JTextField(dateText, 11);
        AutoSuggestSupport.install(nextMonthVaccineField, suggestionCatalog::vaccineNames, v -> calculateNextMonth());

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Estadísticas de Vacunación");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Conteos paralelos de dosis aplicadas en la última semana y vacunas programadas para el mes siguiente");
        subtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        titleStack.add(title);
        titleStack.add(subtitle);
        add(titleStack, BorderLayout.NORTH);

        lastWeekModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Vacuna Aplicada", "Fecha"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        nextMonthModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Vacuna Próxima", "Fecha Programada"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        JPanel cols = new JPanel(new GridLayout(1, 2, 16, 0));
        cols.setOpaque(false);
        cols.add(buildLastWeekCard());
        cols.add(buildNextMonthCard());
        add(cols, BorderLayout.CENTER);

        Runnable applyColors = () -> {
            CatppuccinPalette p = ThemeManager.palette();
            subtitle.setForeground(ThemeManager.color(p.subtext0()));
            lastWeekKpiValue.setForeground(ThemeManager.color(p.sapphire()));
            lastWeekSubtitle.setForeground(ThemeManager.color(p.subtext0()));
            nextMonthKpiValue.setForeground(ThemeManager.color(p.peach()));
            nextMonthSubtitle.setForeground(ThemeManager.color(p.subtext0()));
        };
        applyColors.run();
        ThemeManager.addListener((m, p) -> applyColors.run());
    }

    private RoundedCardPanel buildLastWeekCard() {
        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 12));

        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        JLabel hdr = new JLabel("Total de Vacunas Aplicadas (Última Semana)");
        hdr.setFont(ThemeManager.uiBoldFont().deriveFont(15f));

        JPanel filter = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filter.setOpaque(false);
        lastWeekDateField.setFont(ThemeManager.monoFont().deriveFont(12.5f));
        JButton calcBtn = GuiHelpers.createPrimaryButton("Calcular");
        calcBtn.addActionListener(e -> calculateLastWeek());
        filter.add(new JLabel("Fecha trabajo:"));
        filter.add(lastWeekDateField);
        filter.add(calcBtn);

        JPanel kpiBox = new JPanel(new GridLayout(2, 1, 0, 2));
        kpiBox.setOpaque(false);
        lastWeekKpiValue.setFont(ThemeManager.uiBoldFont().deriveFont(28f));
        lastWeekSubtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        kpiBox.add(lastWeekKpiValue);
        kpiBox.add(lastWeekSubtitle);

        top.add(hdr, BorderLayout.NORTH);
        top.add(filter, BorderLayout.CENTER);
        top.add(kpiBox, BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        JTable tbl = GuiHelpers.createStyledTable(lastWeekModel);
        tbl.getColumnModel().getColumn(1).setMaxWidth(80);
        tbl.getColumnModel().getColumn(3).setMaxWidth(115);
        JScrollPane scroll = new JScrollPane(tbl);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private RoundedCardPanel buildNextMonthCard() {
        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 12));

        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        JLabel hdr = new JLabel("Vacuna Próxima en el Siguiente Mes");
        hdr.setFont(ThemeManager.uiBoldFont().deriveFont(15f));

        JPanel filter = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filter.setOpaque(false);
        nextMonthDateField.setFont(ThemeManager.monoFont().deriveFont(12.5f));
        JButton calcBtn = GuiHelpers.createSecondaryAccentButton("Calcular");
        calcBtn.addActionListener(e -> calculateNextMonth());
        filter.add(new JLabel("Vacuna:"));
        filter.add(nextMonthVaccineField);
        filter.add(new JLabel("Fecha:"));
        filter.add(nextMonthDateField);
        filter.add(calcBtn);

        JPanel kpiBox = new JPanel(new GridLayout(2, 1, 0, 2));
        kpiBox.setOpaque(false);
        nextMonthKpiValue.setFont(ThemeManager.uiBoldFont().deriveFont(28f));
        nextMonthSubtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        kpiBox.add(nextMonthKpiValue);
        kpiBox.add(nextMonthSubtitle);

        top.add(hdr, BorderLayout.NORTH);
        top.add(filter, BorderLayout.CENTER);
        top.add(kpiBox, BorderLayout.SOUTH);
        card.add(top, BorderLayout.NORTH);

        JTable tbl = GuiHelpers.createStyledTable(nextMonthModel);
        tbl.getColumnModel().getColumn(1).setMaxWidth(80);
        tbl.getColumnModel().getColumn(3).setMaxWidth(115);
        JScrollPane scroll = new JScrollPane(tbl);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    public void setWorkDate(LocalDate date) {
        String formatted = FechaParser.format(date);
        lastWeekDateField.setText(formatted);
        nextMonthDateField.setText(formatted);
    }

    public void calculateLastWeek() {
        if (!service.isConnected()) {
            return;
        }
        LocalDate date;
        try {
            date = FechaParser.parse(lastWeekDateField.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Fecha inválida", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Calculando vacunas aplicadas en última semana...",
                () -> service.statsAppliedLastWeek(date),
                result -> {
                    AppliedLastWeekStatsResponse data = result.data();
                    lastWeekKpiValue.setText(data.totalVaccinesApplied() + " dosis");
                    lastWeekSubtitle.setText(String.format(
                            "%d pacientes entre %s y %s",
                            data.totalPatients(), data.fromDate(), data.toDate()));
                    lastWeekModel.setRowCount(0);
                    for (MonthlyPatientEntryDto item : data.breakdown()) {
                        for (VacunaDto v : item.vacunas()) {
                            lastWeekModel.addRow(new Object[]{
                                    item.nombre(), item.edad() + " años", v.nombre(), v.fecha()
                            });
                        }
                    }
                },
                "Estadística semanal calculada");
    }

    public void calculateNextMonth() {
        if (!service.isConnected()) {
            return;
        }
        String vacName = nextMonthVaccineField.getText();
        LocalDate date;
        try {
            if (vacName == null || vacName.isBlank()) {
                throw new IllegalArgumentException("Ingresa el nombre de la vacuna");
            }
            date = FechaParser.parse(nextMonthDateField.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Calculando vacunas programadas para siguiente mes...",
                () -> service.statsUpcomingVaccineNextMonth(vacName, date),
                result -> {
                    NextMonthVaccineStatsResponse data = result.data();
                    nextMonthKpiValue.setText(data.totalDosesScheduled() + " dosis");
                    nextMonthSubtitle.setText(String.format(
                            "Vacuna '%s' en %02d/%04d (%d pacientes)",
                            data.vaccineName(), data.targetMonth(), data.targetYear(), data.totalPatients()));
                    nextMonthModel.setRowCount(0);
                    for (MonthlyPatientEntryDto item : data.breakdown()) {
                        for (VacunaDto v : item.vacunas()) {
                            nextMonthModel.addRow(new Object[]{
                                    item.nombre(), item.edad() + " años", v.nombre(), v.fecha()
                            });
                        }
                    }
                },
                "Estadística de próximo mes calculada");
    }
}
