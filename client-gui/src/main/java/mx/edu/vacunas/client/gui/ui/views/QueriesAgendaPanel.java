package mx.edu.vacunas.client.gui.ui.views;

import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.GuiHelpers;
import mx.edu.vacunas.client.gui.ui.components.RoundedCardPanel;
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
 * Sección 4: Consultas y Agenda (Mes actual, Vacuna en próximos 7 días, Intervalo de edades).
 */
public class QueriesAgendaPanel extends JPanel {

    private final VacunasClientService service;
    private final ThreadTelemetryBar telemetryBar;
    private final JTabbedPane tabs = new JTabbedPane();

    // Tab 0: Aplicadas en el Mes Actual
    private final JTextField monthDateField;
    private final JLabel kpiMonthVal;
    private final JLabel kpiPatientsVal;
    private final JLabel kpiDosesVal;
    private final DefaultTableModel monthTableModel;

    // Tab 1: Próximos 7 Días por Vacuna
    private final JTextField next7VaccineField = new JTextField("influenza", 18);
    private final JTextField next7DateField;
    private final JLabel next7SummaryLabel = new JLabel("Ingrese el nombre de vacuna y fecha de trabajo.");
    private final DefaultTableModel next7TableModel;

    // Tab 2: Intervalo de Edades
    private final JTextField minAgeField = new JTextField("0", 4);
    private final JTextField maxAgeField = new JTextField("5", 4);
    private final JTextField ageDateField;
    private final JLabel ageSummaryLabel = new JLabel("Ingrese edad mínima, máxima y fecha de referencia.");
    private final DefaultTableModel ageTableModel;

    public QueriesAgendaPanel(VacunasClientService service, ThreadTelemetryBar telemetryBar, LocalDate initialDate) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        String dateText = FechaParser.format(initialDate);

        this.monthDateField = new JTextField(dateText, 11);
        this.next7DateField = new JTextField(dateText, 11);
        this.ageDateField = new JTextField(dateText, 11);

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Consultas y Agenda Clínica");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Consultas alfabéticas por mes actual, próximos 7 días e intervalo de edades");
        subtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        titleStack.add(title);
        titleStack.add(subtitle);
        add(titleStack, BorderLayout.NORTH);

        // --- TAB 0: Aplicadas Mes Actual ---
        JPanel kpiRow = new JPanel(new GridLayout(1, 3, 12, 0));
        kpiRow.setOpaque(false);
        kpiMonthVal = createKpiCard(kpiRow, "Mes / Año", "-");
        kpiPatientsVal = createKpiCard(kpiRow, "Pacientes Atendidos", "0");
        kpiDosesVal = createKpiCard(kpiRow, "Dosis Aplicadas", "0");
        monthTableModel = new DefaultTableModel(new String[]{"Nombre del Paciente", "Edad", "Vacuna Aplicada", "Fecha"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // --- TAB 1: Próximos 7 Días ---
        next7TableModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Vacuna Programada", "Fecha Programada"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // --- TAB 2: Intervalo de Edades ---
        ageTableModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Nacimiento", "Aplicadas", "Próximas"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        tabs.addTab("Aplicadas del Mes", buildMonthlyTab(kpiRow));
        tabs.addTab("Próximos 7 Días", buildNext7Tab());
        tabs.addTab("Intervalo de Edades", buildAgeRangeTab());
        add(tabs, BorderLayout.CENTER);

        Runnable applyColors = () -> {
            CatppuccinPalette p = ThemeManager.palette();
            subtitle.setForeground(ThemeManager.color(p.subtext0()));
            kpiMonthVal.setForeground(ThemeManager.color(p.sapphire()));
            kpiPatientsVal.setForeground(ThemeManager.color(p.teal()));
            kpiDosesVal.setForeground(ThemeManager.color(p.peach()));
            next7SummaryLabel.setForeground(ThemeManager.color(p.peach()));
            ageSummaryLabel.setForeground(ThemeManager.color(p.sapphire()));
        };
        applyColors.run();
        ThemeManager.addListener((m, p) -> applyColors.run());
    }

    private JPanel buildMonthlyTab(JPanel kpiRow) {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel filter = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        monthDateField.setFont(ThemeManager.monoFont().deriveFont(13f));
        JButton btn = GuiHelpers.createPrimaryButton("Consultar Mes");
        btn.addActionListener(e -> queryCurrentMonth());
        filter.add(new JLabel("Fecha de trabajo (DD/MM/AAAA):"));
        filter.add(monthDateField);
        filter.add(btn);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        top.add(filter, BorderLayout.NORTH);
        top.add(kpiRow, BorderLayout.CENTER);
        panel.add(top, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout());
        JTable tbl = GuiHelpers.createStyledTable(monthTableModel);
        tbl.getColumnModel().getColumn(1).setMaxWidth(90);
        tbl.getColumnModel().getColumn(3).setMaxWidth(130);
        JScrollPane scroll = new JScrollPane(tbl);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(scroll, BorderLayout.CENTER);
        panel.add(tableCard, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildNext7Tab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel filter = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        next7DateField.setFont(ThemeManager.monoFont().deriveFont(13f));
        JButton btn = GuiHelpers.createSecondaryAccentButton("Consultar Próximos 7 Días");
        btn.addActionListener(e -> queryNext7Days());
        next7SummaryLabel.setFont(ThemeManager.uiBoldFont());

        filter.add(new JLabel("Vacuna:"));
        filter.add(next7VaccineField);
        filter.add(new JLabel("Fecha inicio (DD/MM/AAAA):"));
        filter.add(next7DateField);
        filter.add(btn);
        filter.add(Box.createHorizontalStrut(8));
        filter.add(next7SummaryLabel);
        panel.add(filter, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout());
        JTable tbl = GuiHelpers.createStyledTable(next7TableModel);
        tbl.getColumnModel().getColumn(1).setMaxWidth(90);
        tbl.getColumnModel().getColumn(3).setMaxWidth(140);
        JScrollPane scroll = new JScrollPane(tbl);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(scroll, BorderLayout.CENTER);
        panel.add(tableCard, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildAgeRangeTab() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel filter = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        ageDateField.setFont(ThemeManager.monoFont().deriveFont(13f));
        JButton btn = GuiHelpers.createPrimaryButton("Buscar por Edades");
        btn.addActionListener(e -> queryAgeRange());
        ageSummaryLabel.setFont(ThemeManager.uiBoldFont());

        filter.add(new JLabel("Edad mínima:"));
        filter.add(minAgeField);
        filter.add(new JLabel("Edad máxima:"));
        filter.add(maxAgeField);
        filter.add(new JLabel("Fecha referencia:"));
        filter.add(ageDateField);
        filter.add(btn);
        filter.add(Box.createHorizontalStrut(8));
        filter.add(ageSummaryLabel);
        panel.add(filter, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout());
        JTable tbl = GuiHelpers.createStyledTable(ageTableModel);
        tbl.getColumnModel().getColumn(1).setMaxWidth(90);
        tbl.getColumnModel().getColumn(2).setMaxWidth(120);
        tbl.getColumnModel().getColumn(3).setMaxWidth(90);
        tbl.getColumnModel().getColumn(4).setMaxWidth(90);
        JScrollPane scroll = new JScrollPane(tbl);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(scroll, BorderLayout.CENTER);
        panel.add(tableCard, BorderLayout.CENTER);
        return panel;
    }

    public void setWorkDate(LocalDate date) {
        String formatted = FechaParser.format(date);
        monthDateField.setText(formatted);
        next7DateField.setText(formatted);
        ageDateField.setText(formatted);
    }

    public void reloadCurrent() {
        if (!service.isConnected()) {
            return;
        }
        int idx = tabs.getSelectedIndex();
        if (idx == 0) {
            queryCurrentMonth();
        } else if (idx == 1) {
            queryNext7Days();
        } else {
            queryAgeRange();
        }
    }

    public void queryCurrentMonth() {
        if (!service.isConnected()) {
            return;
        }
        LocalDate date;
        try {
            date = FechaParser.parse(monthDateField.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Fecha inválida", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Consultando vacunas aplicadas del mes...",
                () -> service.appliedVaccinesCurrentMonth(date),
                result -> {
                    MonthlyVaccinesResponse data = result.data();
                    monthTableModel.setRowCount(0);
                    int doses = 0;
                    for (MonthlyPatientEntryDto item : data.items()) {
                        for (VacunaDto vac : item.vacunas()) {
                            doses++;
                            monthTableModel.addRow(new Object[]{
                                    item.nombre(), item.edad() + " años", vac.nombre(), vac.fecha()
                            });
                        }
                    }
                    kpiMonthVal.setText(String.format("%02d / %04d", data.month(), data.year()));
                    kpiPatientsVal.setText(String.valueOf(data.totalMatched()));
                    kpiDosesVal.setText(String.valueOf(doses));
                },
                "Consulta mensual completada");
    }

    public void queryNext7Days() {
        if (!service.isConnected()) {
            return;
        }
        LocalDate date;
        String vacName = next7VaccineField.getText();
        try {
            if (vacName == null || vacName.isBlank()) {
                throw new IllegalArgumentException("Ingresa el nombre de la vacuna");
            }
            date = FechaParser.parse(next7DateField.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Consultando próximos 7 días...",
                () -> service.upcomingVaccineNext7Days(vacName, date),
                result -> {
                    UpcomingNext7DaysResponse data = result.data();
                    next7TableModel.setRowCount(0);
                    for (MonthlyPatientEntryDto item : data.items()) {
                        for (VacunaDto v : item.vacunas()) {
                            next7TableModel.addRow(new Object[]{
                                    item.nombre(), item.edad() + " años", v.nombre(), v.fecha()
                            });
                        }
                    }
                    next7SummaryLabel.setText(String.format(
                            "%d pacientes entre %s y %s",
                            data.totalMatched(), data.fromDate(), data.toDate()));
                },
                "Agenda de 7 días cargada");
    }

    public void queryAgeRange() {
        if (!service.isConnected()) {
            return;
        }
        int minAge;
        int maxAge;
        LocalDate date;
        try {
            minAge = Integer.parseInt(minAgeField.getText().trim());
            maxAge = Integer.parseInt(maxAgeField.getText().trim());
            if (minAge < 0 || maxAge < minAge) {
                throw new IllegalArgumentException("Debe cumplir 0 <= edad mínima <= edad máxima");
            }
            date = FechaParser.parse(ageDateField.getText());
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, "Rango o fecha inválidos: " + ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Buscando pacientes por intervalo de edad...",
                () -> service.findByAgeRange(minAge, maxAge, date),
                result -> {
                    AgeRangeResponse data = result.data();
                    ageTableModel.setRowCount(0);
                    for (PatientWithAgeDto item : data.items()) {
                        PacienteDto p = item.paciente();
                        ageTableModel.addRow(new Object[]{
                                p.nombre(), item.edad() + " años", p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()
                        });
                    }
                    ageSummaryLabel.setText(data.totalMatched() + " pacientes entre " + data.minAge() + " y " + data.maxAge() + " años");
                },
                "Búsqueda por edades completada");
    }

    private static JLabel createKpiCard(JPanel container, String caption, String initialValue) {
        RoundedCardPanel card = new RoundedCardPanel(new GridLayout(2, 1, 0, 4));
        JLabel capLbl = new JLabel(caption);
        capLbl.setFont(ThemeManager.uiFont().deriveFont(12f));
        JLabel valLbl = new JLabel(initialValue);
        valLbl.setFont(ThemeManager.uiBoldFont().deriveFont(22f));
        card.add(capLbl);
        card.add(valLbl);
        container.add(card);
        ThemeManager.addListener((m, p) -> capLbl.setForeground(ThemeManager.color(p.subtext0())));
        capLbl.setForeground(ThemeManager.color(ThemeManager.palette().subtext0()));
        return valLbl;
    }
}
