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
 * Sección 4: Consultas y Agenda (Mes actual, Agenda flexible de vacunas próximas e Intervalo de edades).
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

    // Tab 1: Agenda de Vacunas Próximas (Fecha / Paciente / Vacuna independientes o combinados)
    private final JTextField agendaPatientField = new JTextField(18);
    private final JTextField agendaVaccineField = new JTextField(15);
    private final JComboBox<AgendaDateMode> agendaDateModeBox = new JComboBox<>(AgendaDateMode.values());
    private final JTextField agendaDateField;
    private final JLabel agendaSummaryLabel = new JLabel("Busca por fecha, por paciente o por vacuna (al menos uno).");
    private final DefaultTableModel agendaTableModel;

    // Tab 2: Intervalo de Edades
    private final JTextField minAgeField = new JTextField("0", 4);
    private final JTextField maxAgeField = new JTextField("5", 4);
    private final JTextField ageDateField;
    private final JLabel ageSummaryLabel = new JLabel("Ingrese edad mínima, máxima y fecha de referencia.");
    private final DefaultTableModel ageTableModel;

    public QueriesAgendaPanel(
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            SuggestionCatalog suggestionCatalog,
            LocalDate initialDate) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        String dateText = FechaParser.format(initialDate);

        this.monthDateField = new JTextField(dateText, 11);
        this.agendaDateField = new JTextField(dateText, 11);
        this.ageDateField = new JTextField(dateText, 11);

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Consultas y Agenda Clínica");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Aplicadas del mes, agenda flexible (fecha, paciente o vacuna) e intervalo de edades");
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

        // --- TAB 1: Agenda de Vacunas Próximas ---
        agendaTableModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Vacuna Programada", "Fecha Programada"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // --- TAB 2: Intervalo de Edades ---
        ageTableModel = new DefaultTableModel(new String[]{"Paciente", "Edad", "Nacimiento", "Aplicadas", "Próximas"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        tabs.addTab("Aplicadas del Mes", buildMonthlyTab(kpiRow));
        tabs.addTab("Agenda de Vacunas Próximas", buildAgendaTab(suggestionCatalog));
        tabs.addTab("Intervalo de Edades", buildAgeRangeTab());
        add(tabs, BorderLayout.CENTER);

        Runnable applyColors = () -> {
            CatppuccinPalette p = ThemeManager.palette();
            subtitle.setForeground(ThemeManager.color(p.subtext0()));
            kpiMonthVal.setForeground(ThemeManager.color(p.sapphire()));
            kpiPatientsVal.setForeground(ThemeManager.color(p.teal()));
            kpiDosesVal.setForeground(ThemeManager.color(p.peach()));
            agendaSummaryLabel.setForeground(ThemeManager.color(p.peach()));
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

    private JPanel buildAgendaTab(SuggestionCatalog suggestionCatalog) {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel filterCard = new RoundedCardPanel(new GridLayout(2, 1, 0, 6));
        agendaDateField.setFont(ThemeManager.monoFont().deriveFont(13f));
        JButton searchBtn = GuiHelpers.createSecondaryAccentButton("Consultar Agenda");
        JButton clearBtn = new JButton("Limpiar Filtros");
        agendaSummaryLabel.setFont(ThemeManager.uiBoldFont());

        AutoSuggestSupport.install(agendaPatientField, suggestionCatalog::patientNames, s -> queryNext7Days());
        AutoSuggestSupport.install(agendaVaccineField, suggestionCatalog::vaccineNames, s -> queryNext7Days());
        agendaPatientField.addActionListener(e -> queryNext7Days());
        agendaVaccineField.addActionListener(e -> queryNext7Days());
        agendaDateField.addActionListener(e -> queryNext7Days());

        agendaDateModeBox.addActionListener(e -> {
            AgendaDateMode mode = (AgendaDateMode) agendaDateModeBox.getSelectedItem();
            agendaDateField.setEnabled(mode != AgendaDateMode.ANY_DATE);
        });
        searchBtn.addActionListener(e -> queryNext7Days());
        clearBtn.addActionListener(e -> {
            agendaPatientField.setText("");
            agendaVaccineField.setText("");
            agendaDateModeBox.setSelectedItem(AgendaDateMode.NEXT_7_DAYS);
            agendaDateField.setEnabled(true);
            queryNext7Days();
        });

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        row1.setOpaque(false);
        row1.add(new JLabel("Paciente (opc.):"));
        row1.add(agendaPatientField);
        row1.add(new JLabel("Vacuna (opc.):"));
        row1.add(agendaVaccineField);
        row1.add(new JLabel("Fecha:"));
        row1.add(agendaDateModeBox);
        row1.add(agendaDateField);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        row2.setOpaque(false);
        row2.add(searchBtn);
        row2.add(clearBtn);
        row2.add(Box.createHorizontalStrut(8));
        row2.add(agendaSummaryLabel);

        filterCard.add(row1);
        filterCard.add(row2);
        panel.add(filterCard, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout());
        JTable tbl = GuiHelpers.createStyledTable(agendaTableModel);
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
        agendaDateField.setText(formatted);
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
        String patientFilter = agendaPatientField.getText() == null ? "" : agendaPatientField.getText().trim();
        String vacFilter = agendaVaccineField.getText() == null ? "" : agendaVaccineField.getText().trim();
        AgendaDateMode mode = (AgendaDateMode) agendaDateModeBox.getSelectedItem();
        if (mode == null) {
            mode = AgendaDateMode.NEXT_7_DAYS;
        }

        String formattedDate = null;
        try {
            if (mode != AgendaDateMode.ANY_DATE) {
                formattedDate = FechaParser.format(FechaParser.parse(agendaDateField.getText()));
            } else if (!agendaDateField.getText().isBlank() && FechaParser.isValid(agendaDateField.getText())) {
                formattedDate = FechaParser.format(FechaParser.parse(agendaDateField.getText()));
            }
            if (patientFilter.isEmpty() && vacFilter.isEmpty() && mode == AgendaDateMode.ANY_DATE) {
                throw new IllegalArgumentException(
                        "Ingresa al menos una fecha, un nombre de paciente o un nombre de vacuna.");
            }
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Agenda", JOptionPane.WARNING_MESSAGE);
            return;
        }

        UpcomingNext7DaysRequest req = new UpcomingNext7DaysRequest(
                patientFilter.isEmpty() ? null : patientFilter,
                vacFilter.isEmpty() ? null : vacFilter,
                formattedDate,
                mode);

        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Consultando agenda de vacunas próximas...",
                () -> service.searchAgenda(req),
                result -> {
                    UpcomingNext7DaysResponse data = result.data();
                    agendaTableModel.setRowCount(0);
                    for (MonthlyPatientEntryDto item : data.items()) {
                        for (VacunaDto v : item.vacunas()) {
                            agendaTableModel.addRow(new Object[]{
                                    item.nombre(), item.edad() + " años", v.nombre(), v.fecha()
                            });
                        }
                    }
                    String rangeDesc = switch (data.dateMode()) {
                        case ANY_DATE -> "todas las fechas";
                        case EXACT_DATE -> "fecha " + data.fromDate();
                        case NEXT_7_DAYS -> "del " + data.fromDate() + " al " + data.toDate();
                    };
                    agendaSummaryLabel.setText(String.format(
                            "%d pacientes (%d dosis) · %s",
                            data.totalMatched(), data.totalDoses(), rangeDesc));
                },
                "Agenda cargada");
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
                                p.nombreVisible(), item.edad() + " años", p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()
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
