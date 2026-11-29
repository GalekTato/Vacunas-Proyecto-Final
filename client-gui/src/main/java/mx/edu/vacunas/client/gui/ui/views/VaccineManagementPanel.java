package mx.edu.vacunas.client.gui.ui.views;

import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.AutoSuggestSupport;
import mx.edu.vacunas.client.gui.ui.components.GuiHelpers;
import mx.edu.vacunas.client.gui.ui.components.RoundedCardPanel;
import mx.edu.vacunas.client.gui.ui.components.SuggestionCatalog;
import mx.edu.vacunas.client.gui.ui.components.ThreadTelemetryBar;
import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.PacienteFileSerializer;
import mx.edu.vacunas.common.protocol.dto.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;

/**
 * Sección 3: Gestión de Vacunas (Registrar aplicación, Agregar próxima, Modificar/Eliminar vacuna).
 */
public class VaccineManagementPanel extends JPanel {

    private final VacunasClientService service;
    private final ThreadTelemetryBar telemetryBar;
    private final Runnable onDataMutated;
    private LocalDate workDate;

    private final JTabbedPane tabs = new JTabbedPane();

    // Tab 0: Registrar Aplicación
    private final JTextField appPatientField = new JTextField(26);
    private final JTextField appVacNameField = new JTextField(22);
    private final JTextField appVacDateField = new JTextField(12);
    private final JCheckBox removeMatchingCheck = new JCheckBox("Si existe en próximas, retirarla automáticamente", true);

    // Tab 1: Agregar Próxima
    private final JTextField proxPatientField = new JTextField(26);
    private final JTextField proxVacNameField = new JTextField(22);
    private final JTextField proxVacDateField = new JTextField(12);

    // Tab 2: Modificar / Eliminar Vacuna
    private final JTextField editPatientField = new JTextField(24);
    private final JLabel loadedPatientLabel = new JLabel("Busque un paciente para cargar sus vacunas");
    private final DefaultTableModel appliedModel;
    private final JTable appliedTable;
    private final DefaultTableModel upcomingModel;
    private final JTable upcomingTable;
    private final JLabel selectedTypeLabel = new JLabel("-");
    private final JTextField editVacNameField = new JTextField(22);
    private final JTextField editVacDateField = new JTextField(12);

    private PacienteDto loadedPatient;
    private TipoVacuna selectedTipo;
    private int selectedIndex = -1;

    public VaccineManagementPanel(
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            SuggestionCatalog suggestionCatalog,
            LocalDate initialDate,
            Runnable onDataMutated) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        this.workDate = initialDate;
        this.onDataMutated = onDataMutated;

        String formatted = FechaParser.format(initialDate);
        appVacDateField.setText(formatted);
        proxVacDateField.setText(formatted);

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Gestión de Vacunas");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Registro de dosis aplicadas, programación de próximas y edición/eliminación con sugerencias");
        subtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        titleStack.add(title);
        titleStack.add(subtitle);
        add(titleStack, BorderLayout.NORTH);

        appliedModel = new DefaultTableModel(new String[]{"#", "Vacuna Aplicada", "Fecha"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        appliedTable = GuiHelpers.createStyledTable(appliedModel);
        appliedTable.getColumnModel().getColumn(0).setMaxWidth(45);

        upcomingModel = new DefaultTableModel(new String[]{"#", "Vacuna Próxima", "Fecha"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        upcomingTable = GuiHelpers.createStyledTable(upcomingModel);
        upcomingTable.getColumnModel().getColumn(0).setMaxWidth(45);

        AutoSuggestSupport.install(appPatientField, suggestionCatalog::patientNames, null);
        AutoSuggestSupport.install(appVacNameField, suggestionCatalog::vaccineNames, null);
        AutoSuggestSupport.install(proxPatientField, suggestionCatalog::patientNames, null);
        AutoSuggestSupport.install(proxVacNameField, suggestionCatalog::vaccineNames, null);
        AutoSuggestSupport.install(editPatientField, suggestionCatalog::patientNames, this::loadPatientVaccines);
        AutoSuggestSupport.install(editVacNameField, suggestionCatalog::vaccineNames, null);

        tabs.addTab("Registrar Aplicación", buildApplyTab());
        tabs.addTab("Agregar Próxima", buildUpcomingTab());
        tabs.addTab("Modificar o Eliminar Vacuna", buildEditTab());
        add(tabs, BorderLayout.CENTER);

        subtitle.setForeground(ThemeManager.color(ThemeManager.palette().subtext0()));
        ThemeManager.addListener((m, p) -> subtitle.setForeground(ThemeManager.color(p.subtext0())));
    }

    private JPanel buildApplyTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 12));
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 6, 8, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        addRow(form, gbc, 0, "Paciente (con sugerencias):", appPatientField);
        addRow(form, gbc, 1, "Nombre de vacuna aplicada:", appVacNameField);
        addRow(form, gbc, 2, "Fecha de aplicación (DD/MM/AAAA):", appVacDateField);

        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 2;
        removeMatchingCheck.setOpaque(false);
        form.add(removeMatchingCheck, gbc);
        gbc.gridy = 4; gbc.weighty = 1.0;
        form.add(Box.createGlue(), gbc);
        card.add(form, BorderLayout.CENTER);

        JButton saveBtn = GuiHelpers.createPrimaryButton("Registrar Aplicación");
        saveBtn.addActionListener(e -> submitRegisterApplied());
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.setOpaque(false);
        footer.add(saveBtn);
        card.add(footer, BorderLayout.SOUTH);

        wrapper.add(card, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildUpcomingTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 12));
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 6, 8, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        addRow(form, gbc, 0, "Paciente (con sugerencias):", proxPatientField);
        addRow(form, gbc, 1, "Nombre de vacuna próxima:", proxVacNameField);
        addRow(form, gbc, 2, "Fecha programada (DD/MM/AAAA):", proxVacDateField);
        gbc.gridy = 3; gbc.gridwidth = 2; gbc.weighty = 1.0;
        form.add(Box.createGlue(), gbc);
        card.add(form, BorderLayout.CENTER);

        JButton saveBtn = GuiHelpers.createSecondaryAccentButton("Agregar Vacuna Próxima");
        saveBtn.addActionListener(e -> submitAddUpcoming());
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.setOpaque(false);
        footer.add(saveBtn);
        card.add(footer, BorderLayout.SOUTH);

        wrapper.add(card, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildEditTab() {
        JPanel wrapper = new JPanel(new BorderLayout(0, 12));
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel searchBar = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        JButton loadBtn = GuiHelpers.createPrimaryButton("Cargar Vacunas");
        loadBtn.addActionListener(e -> loadPatientVaccines(editPatientField.getText()));
        editPatientField.addActionListener(e -> loadPatientVaccines(editPatientField.getText()));
        loadedPatientLabel.setFont(ThemeManager.uiBoldFont());
        searchBar.add(new JLabel("Paciente (con sugerencias):"));
        searchBar.add(editPatientField);
        searchBar.add(loadBtn);
        searchBar.add(Box.createHorizontalStrut(8));
        searchBar.add(loadedPatientLabel);
        wrapper.add(searchBar, BorderLayout.NORTH);

        appliedTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && appliedTable.getSelectedRow() >= 0) {
                upcomingTable.clearSelection();
                selectVaccineRow(TipoVacuna.APLICADA, appliedTable.getSelectedRow());
            }
        });
        upcomingTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && upcomingTable.getSelectedRow() >= 0) {
                appliedTable.clearSelection();
                selectVaccineRow(TipoVacuna.PROXIMA, upcomingTable.getSelectedRow());
            }
        });

        RoundedCardPanel leftCard = new RoundedCardPanel(new BorderLayout(0, 8));
        JLabel leftHdr = new JLabel("Vacunas Aplicadas");
        leftHdr.setFont(ThemeManager.uiBoldFont().deriveFont(14f));
        JScrollPane leftScroll = new JScrollPane(appliedTable);
        leftScroll.setBorder(BorderFactory.createEmptyBorder());
        leftCard.add(leftHdr, BorderLayout.NORTH);
        leftCard.add(leftScroll, BorderLayout.CENTER);

        RoundedCardPanel rightCard = new RoundedCardPanel(new BorderLayout(0, 8));
        JLabel rightHdr = new JLabel("Vacunas Próximas");
        rightHdr.setFont(ThemeManager.uiBoldFont().deriveFont(14f));
        JScrollPane rightScroll = new JScrollPane(upcomingTable);
        rightScroll.setBorder(BorderFactory.createEmptyBorder());
        rightCard.add(rightHdr, BorderLayout.NORTH);
        rightCard.add(rightScroll, BorderLayout.CENTER);

        JSplitPane tablesSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftCard, rightCard);
        tablesSplit.setResizeWeight(0.5);
        tablesSplit.setDividerSize(12);
        tablesSplit.setOpaque(false);
        tablesSplit.setBorder(BorderFactory.createEmptyBorder());
        wrapper.add(tablesSplit, BorderLayout.CENTER);

        RoundedCardPanel editor = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        selectedTypeLabel.setFont(ThemeManager.monoFont().deriveFont(Font.BOLD, 12f));
        JButton updateBtn = GuiHelpers.createPrimaryButton("Guardar Cambios");
        JButton deleteBtn = GuiHelpers.createDangerButton("Eliminar Vacuna");
        updateBtn.addActionListener(e -> submitModifyOrDelete(VaccineAction.UPDATE));
        deleteBtn.addActionListener(e -> submitModifyOrDelete(VaccineAction.DELETE));

        editor.add(new JLabel("Selección:"));
        editor.add(selectedTypeLabel);
        editor.add(new JLabel("Nombre:"));
        editor.add(editVacNameField);
        editor.add(new JLabel("Fecha (DD/MM/AAAA):"));
        editor.add(editVacDateField);
        editor.add(updateBtn);
        editor.add(deleteBtn);
        wrapper.add(editor, BorderLayout.SOUTH);

        ThemeManager.addListener((m, p) -> {
            leftHdr.setForeground(ThemeManager.color(p.sapphire()));
            rightHdr.setForeground(ThemeManager.color(p.peach()));
        });
        leftHdr.setForeground(ThemeManager.color(ThemeManager.palette().sapphire()));
        rightHdr.setForeground(ThemeManager.color(ThemeManager.palette().peach()));

        return wrapper;
    }

    public void setWorkDate(LocalDate workDate) {
        this.workDate = workDate;
    }

    public void openForPatient(String patientName) {
        appPatientField.setText(patientName);
        proxPatientField.setText(patientName);
        editPatientField.setText(patientName);
        tabs.setSelectedIndex(2);
        loadPatientVaccines(patientName);
    }

    private void loadPatientVaccines(String patientName) {
        if (!service.isConnected()) {
            return;
        }
        if (patientName == null || patientName.isBlank()) {
            JOptionPane.showMessageDialog(this, "Ingresa el nombre del paciente.", "Vacunas", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Cargando vacunas del paciente...",
                () -> service.getPatientDetail(patientName, workDate),
                result -> applyLoadedPatient(result.data().paciente()),
                "Vacunas cargadas");
    }

    private void applyLoadedPatient(PacienteDto paciente) {
        this.loadedPatient = paciente;
        this.selectedTipo = null;
        this.selectedIndex = -1;
        selectedTypeLabel.setText("-");
        editVacNameField.setText("");
        editVacDateField.setText("");

        loadedPatientLabel.setText(paciente.nombreVisible());
        appliedModel.setRowCount(0);
        for (int i = 0; i < paciente.aplicadas().size(); i++) {
            VacunaDto v = paciente.aplicadas().get(i);
            appliedModel.addRow(new Object[]{i + 1, v.nombre(), v.fecha()});
        }

        upcomingModel.setRowCount(0);
        for (int i = 0; i < paciente.proximas().size(); i++) {
            VacunaDto v = paciente.proximas().get(i);
            upcomingModel.addRow(new Object[]{i + 1, v.nombre(), v.fecha()});
        }
    }

    private void selectVaccineRow(TipoVacuna tipo, int row) {
        if (loadedPatient == null) {
            return;
        }
        var list = (tipo == TipoVacuna.APLICADA) ? loadedPatient.aplicadas() : loadedPatient.proximas();
        if (row < 0 || row >= list.size()) {
            return;
        }
        VacunaDto v = list.get(row);
        this.selectedTipo = tipo;
        this.selectedIndex = row;
        selectedTypeLabel.setText(tipo.name() + " #" + (row + 1));
        editVacNameField.setText(v.nombre());
        editVacDateField.setText(v.fecha());
    }

    private void submitRegisterApplied() {
        if (!service.isConnected()) {
            return;
        }
        try {
            if (appPatientField.getText().isBlank()) {
                throw new IllegalArgumentException("El nombre del paciente es obligatorio");
            }
            PacienteFileSerializer.validateVaccineName(appVacNameField.getText());
            LocalDate date = FechaParser.parse(appVacDateField.getText());

            RegisterVaccineRequest req = new RegisterVaccineRequest(
                    appPatientField.getText().trim(),
                    appVacNameField.getText().trim(),
                    FechaParser.format(date),
                    removeMatchingCheck.isSelected());
            GuiHelpers.runAsync(
                    this,
                    service,
                    telemetryBar,
                    "Registrando aplicación de vacuna...",
                    () -> service.registerAppliedVaccine(req),
                    result -> {
                        appVacNameField.setText("");
                        onDataMutated.run();
                        JOptionPane.showMessageDialog(
                                this,
                                "Aplicación registrada para '" + result.data().paciente().nombreVisible() + "'."
                                        + (result.data().removedFromUpcoming() ? "\nSe retiró automáticamente de próximas." : ""),
                                "Registro Exitoso",
                                JOptionPane.INFORMATION_MESSAGE);
                    },
                    "Aplicación registrada");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submitAddUpcoming() {
        if (!service.isConnected()) {
            return;
        }
        try {
            if (proxPatientField.getText().isBlank()) {
                throw new IllegalArgumentException("El nombre del paciente es obligatorio");
            }
            PacienteFileSerializer.validateVaccineName(proxVacNameField.getText());
            LocalDate date = FechaParser.parse(proxVacDateField.getText());

            RegisterVaccineRequest req = new RegisterVaccineRequest(
                    proxPatientField.getText().trim(),
                    proxVacNameField.getText().trim(),
                    FechaParser.format(date),
                    false);
            GuiHelpers.runAsync(
                    this,
                    service,
                    telemetryBar,
                    "Agregando vacuna próxima...",
                    () -> service.addUpcomingVaccine(req),
                    result -> {
                        proxVacNameField.setText("");
                        onDataMutated.run();
                        JOptionPane.showMessageDialog(
                                this,
                                "Vacuna próxima agregada a '" + result.data().paciente().nombreVisible() + "'.",
                                "Programación Exitosa",
                                JOptionPane.INFORMATION_MESSAGE);
                    },
                    "Vacuna próxima agregada");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submitModifyOrDelete(VaccineAction action) {
        if (!service.isConnected()) {
            return;
        }
        if (loadedPatient == null || selectedTipo == null || selectedIndex < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona una vacuna de alguna tabla primero.", "Edición de Vacuna", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            String nuevoNombre = null;
            String nuevaFecha = null;
            if (action == VaccineAction.UPDATE) {
                PacienteFileSerializer.validateVaccineName(editVacNameField.getText());
                nuevaFecha = FechaParser.format(FechaParser.parse(editVacDateField.getText()));
                nuevoNombre = editVacNameField.getText().trim();
            } else {
                int confirm = JOptionPane.showConfirmDialog(
                        this,
                        "¿Eliminar la vacuna seleccionada del expediente de '" + loadedPatient.nombreVisible() + "'?",
                        "Confirmar Eliminación",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                if (confirm != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            ModifyVaccineRequest req = new ModifyVaccineRequest(
                    loadedPatient.nombre(),
                    selectedTipo,
                    selectedIndex,
                    action,
                    nuevoNombre,
                    nuevaFecha);
            GuiHelpers.runAsync(
                    this,
                    service,
                    telemetryBar,
                    action == VaccineAction.UPDATE ? "Actualizando vacuna..." : "Eliminando vacuna...",
                    () -> service.modifyOrDeleteVaccine(req),
                    result -> {
                        applyLoadedPatient(result.data().paciente());
                        onDataMutated.run();
                    },
                    action == VaccineAction.UPDATE ? "Vacuna actualizada" : "Vacuna eliminada");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
        }
    }

    private static void addRow(JPanel panel, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1; gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(ThemeManager.uiBoldFont().deriveFont(12.5f));
        panel.add(lbl, gbc);
        gbc.gridx = 1; gbc.weightx = 1.0;
        panel.add(field, gbc);
    }
}
