package mx.edu.vacunas.client.gui.ui.views;

import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.*;
import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.parser.PacienteFileSerializer;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Sección 2: Gestión de Pacientes (Registrar nuevo, Modificar por nombre/nacimiento, Eliminar).
 */
public class PatientManagementPanel extends JPanel {

    private final VacunasClientService service;
    private final ThreadTelemetryBar telemetryBar;
    private final SuggestionCatalog suggestionCatalog;
    private final Runnable onDataMutated;

    private final JTabbedPane tabs = new JTabbedPane();

    // Tab 0: Registrar Nuevo (campos naturales sin requerir comas)
    private final JTextField newFirstNamesField = new JTextField(22);
    private final JTextField newFirstSurnameField = new JTextField(18);
    private final JTextField newSecondSurnameField = new JTextField(18);
    private final JTextField newBirthField = new JTextField("15/05/2023", 12);
    private final JComboBox<TipoVacuna> stagingTypeBox = new JComboBox<>(TipoVacuna.values());
    private final JTextField stagingVacNameField = new JTextField(18);
    private final JTextField stagingVacDateField = new JTextField(12);
    private final WrapPanel stagedChipsPanel = new WrapPanel(6, 6);
    private final List<VacunaDto> stagedApplied = new ArrayList<>();
    private final List<VacunaDto> stagedUpcoming = new ArrayList<>();

    // Tab 1: Modificar Paciente
    private final JComboBox<String> editSearchModeBox = new JComboBox<>(new String[]{"Por Nombre", "Por Fecha de Nacimiento"});
    private final JTextField editSearchField = new JTextField(22);
    private final DefaultTableModel editResultsModel;
    private final JTable editResultsTable;
    private final List<PacienteDto> editResults = new ArrayList<>();
    private final JLabel editOriginalLabel = new JLabel("-");
    private final JTextField editFirstNamesField = new JTextField(22);
    private final JTextField editFirstSurnameField = new JTextField(18);
    private final JTextField editSecondSurnameField = new JTextField(18);
    private final JTextField editNewBirthField = new JTextField(12);
    private String selectedOriginalName;

    // Tab 2: Eliminar Paciente
    private final JComboBox<String> delSearchModeBox = new JComboBox<>(new String[]{"Por Nombre", "Por Fecha de Nacimiento"});
    private final JTextField delSearchField = new JTextField(22);
    private final DefaultTableModel delResultsModel;
    private final JTable delResultsTable;
    private final List<PacienteDto> delResults = new ArrayList<>();
    private final JLabel delTargetLabel = new JLabel("Seleccione un paciente de la tabla para eliminar");
    private PacienteDto selectedToDelete;

    public PatientManagementPanel(
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            SuggestionCatalog suggestionCatalog,
            LocalDate initialDate,
            Runnable onDataMutated) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        this.suggestionCatalog = suggestionCatalog;
        this.onDataMutated = onDataMutated;
        this.stagingVacDateField.setText(FechaParser.format(initialDate));

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Gestión de Pacientes");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Captura natural por nombre y apellidos (almacén preservado con orden original)");
        subtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        titleStack.add(title);
        titleStack.add(subtitle);
        add(titleStack, BorderLayout.NORTH);

        editResultsModel = new DefaultTableModel(new String[]{"Nombre", "Nacimiento", "Aplicadas", "Próximas"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        editResultsTable = GuiHelpers.createStyledTable(editResultsModel);

        delResultsModel = new DefaultTableModel(new String[]{"Nombre", "Nacimiento", "Aplicadas", "Próximas"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        delResultsTable = GuiHelpers.createStyledTable(delResultsModel);

        tabs.addTab("Registrar Nuevo", buildRegisterTab());
        tabs.addTab("Modificar Paciente", buildEditTab());
        tabs.addTab("Eliminar Paciente", buildDeleteTab());
        add(tabs, BorderLayout.CENTER);

        subtitle.setForeground(ThemeManager.color(ThemeManager.palette().subtext0()));
        ThemeManager.addListener((m, p) -> subtitle.setForeground(ThemeManager.color(p.subtext0())));
    }

    private JPanel buildRegisterTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 12));
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        addFormRow(form, gbc, 0, "Nombre(s):", newFirstNamesField);
        addFormRow(form, gbc, 1, "Primer apellido:", newFirstSurnameField);
        addFormRow(form, gbc, 2, "Segundo apellido (opcional):", newSecondSurnameField);
        addFormRow(form, gbc, 3, "Fecha de nacimiento (DD/MM/AAAA):", newBirthField);

        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        form.add(new JSeparator(), gbc);

        gbc.gridwidth = 1;
        addFormRow(form, gbc, 5, "Vacuna inicial - Tipo (opcional):", stagingTypeBox);
        addFormRow(form, gbc, 6, "Nombre de vacuna (opcional):", stagingVacNameField);
        addFormRow(form, gbc, 7, "Fecha de vacuna (DD/MM/AAAA):", stagingVacDateField);
        AutoSuggestSupport.install(stagingVacNameField, suggestionCatalog::vaccineNames, null);

        JPanel stageBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        stageBtns.setOpaque(false);
        JButton addVacBtn = new JButton("Agregar Vacuna a Lista");
        JButton clearVacBtn = new JButton("Limpiar Lista");
        addVacBtn.addActionListener(e -> stageVaccine());
        clearVacBtn.addActionListener(e -> clearStagedVaccines());
        stageBtns.add(addVacBtn);
        stageBtns.add(clearVacBtn);

        gbc.gridx = 0; gbc.gridy = 8; gbc.gridwidth = 2;
        form.add(stageBtns, gbc);

        gbc.gridy = 9; gbc.weighty = 1.0; gbc.fill = GridBagConstraints.BOTH;
        JScrollPane chipsScroll = new JScrollPane(stagedChipsPanel);
        chipsScroll.setBorder(BorderFactory.createEmptyBorder());
        chipsScroll.setOpaque(false);
        chipsScroll.getViewport().setOpaque(false);
        form.add(chipsScroll, gbc);

        card.add(form, BorderLayout.CENTER);

        JButton saveBtn = GuiHelpers.createPrimaryButton("Registrar Paciente");
        saveBtn.addActionListener(e -> submitNewPatient());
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
        JButton searchBtn = GuiHelpers.createPrimaryButton("Buscar");
        Runnable doSearch = () -> runSearch(editSearchModeBox, editSearchField, editResults, editResultsModel);
        searchBtn.addActionListener(e -> doSearch.run());
        editSearchField.addActionListener(e -> doSearch.run());
        AutoSuggestSupport.install(
                editSearchField,
                () -> editSearchModeBox.getSelectedIndex() == 0 ? suggestionCatalog.patientNames() : List.of(),
                selected -> doSearch.run());
        searchBar.add(new JLabel("Criterio:"));
        searchBar.add(editSearchModeBox);
        searchBar.add(editSearchField);
        searchBar.add(searchBtn);
        wrapper.add(searchBar, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout());
        editResultsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = editResultsTable.getSelectedRow();
                if (row >= 0 && row < editResults.size()) {
                    loadPatientIntoEditor(editResults.get(row));
                }
            }
        });
        JScrollPane scroll = new JScrollPane(editResultsTable);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(scroll, BorderLayout.CENTER);

        RoundedCardPanel editorCard = new RoundedCardPanel(new BorderLayout(0, 12));
        editorCard.setPreferredSize(new Dimension(410, 0));
        JLabel hdr = new JLabel("Datos a Modificar");
        hdr.setFont(ThemeManager.uiBoldFont().deriveFont(15f));
        editorCard.add(hdr, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        editOriginalLabel.setFont(ThemeManager.monoFont().deriveFont(Font.BOLD, 12.5f));
        addFormRow(form, gbc, 0, "Registro:", editOriginalLabel);
        addFormRow(form, gbc, 1, "Nombre(s):", editFirstNamesField);
        addFormRow(form, gbc, 2, "Primer apellido:", editFirstSurnameField);
        addFormRow(form, gbc, 3, "Segundo apellido:", editSecondSurnameField);
        addFormRow(form, gbc, 4, "Fecha nac.:", editNewBirthField);
        gbc.gridy = 5; gbc.weighty = 1.0;
        form.add(Box.createGlue(), gbc);
        editorCard.add(form, BorderLayout.CENTER);

        JButton updateBtn = GuiHelpers.createPrimaryButton("Guardar Cambios");
        updateBtn.addActionListener(e -> submitUpdatePatient());
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.setOpaque(false);
        footer.add(updateBtn);
        editorCard.add(footer, BorderLayout.SOUTH);

        JPanel center = new JPanel(new BorderLayout(16, 0));
        center.setOpaque(false);
        center.add(tableCard, BorderLayout.CENTER);
        center.add(editorCard, BorderLayout.EAST);
        wrapper.add(center, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildDeleteTab() {
        JPanel wrapper = new JPanel(new BorderLayout(0, 12));
        wrapper.setOpaque(false);
        wrapper.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel searchBar = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        JButton searchBtn = GuiHelpers.createPrimaryButton("Buscar");
        Runnable doSearch = () -> runSearch(delSearchModeBox, delSearchField, delResults, delResultsModel);
        searchBtn.addActionListener(e -> doSearch.run());
        delSearchField.addActionListener(e -> doSearch.run());
        AutoSuggestSupport.install(
                delSearchField,
                () -> delSearchModeBox.getSelectedIndex() == 0 ? suggestionCatalog.patientNames() : List.of(),
                selected -> doSearch.run());
        searchBar.add(new JLabel("Criterio:"));
        searchBar.add(delSearchModeBox);
        searchBar.add(delSearchField);
        searchBar.add(searchBtn);
        wrapper.add(searchBar, BorderLayout.NORTH);

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout(0, 10));
        delResultsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = delResultsTable.getSelectedRow();
                if (row >= 0 && row < delResults.size()) {
                    selectPatientForDeletion(delResults.get(row));
                }
            }
        });
        JScrollPane scroll = new JScrollPane(delResultsTable);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        delTargetLabel.setFont(ThemeManager.uiBoldFont().deriveFont(13f));
        JButton deleteBtn = GuiHelpers.createDangerButton("Eliminar Paciente");
        deleteBtn.addActionListener(e -> submitDeletePatient());
        footer.add(delTargetLabel, BorderLayout.WEST);
        footer.add(deleteBtn, BorderLayout.EAST);
        tableCard.add(footer, BorderLayout.SOUTH);

        wrapper.add(tableCard, BorderLayout.CENTER);
        return wrapper;
    }

    public void openForEdit(PacienteDto p) {
        tabs.setSelectedIndex(1);
        editSearchModeBox.setSelectedIndex(0);
        editSearchField.setText(p.nombreVisible());
        editResults.clear();
        editResults.add(p);
        editResultsModel.setRowCount(0);
        editResultsModel.addRow(new Object[]{p.nombreVisible(), p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()});
        editResultsTable.setRowSelectionInterval(0, 0);
        loadPatientIntoEditor(p);
    }

    public void openForDelete(PacienteDto p) {
        tabs.setSelectedIndex(2);
        delSearchModeBox.setSelectedIndex(0);
        delSearchField.setText(p.nombreVisible());
        delResults.clear();
        delResults.add(p);
        delResultsModel.setRowCount(0);
        delResultsModel.addRow(new Object[]{p.nombreVisible(), p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()});
        delResultsTable.setRowSelectionInterval(0, 0);
        selectPatientForDeletion(p);
    }

    private void loadPatientIntoEditor(PacienteDto p) {
        this.selectedOriginalName = p.nombre();
        editOriginalLabel.setText(p.nombreVisible());
        NombreFormato.NameParts parts = NombreFormato.splitForForm(p.nombre());
        editFirstNamesField.setText(parts.nombres());
        editFirstSurnameField.setText(parts.primerApellido());
        editSecondSurnameField.setText(parts.segundoApellido());
        editNewBirthField.setText(p.fechaNacimiento());
    }

    private void selectPatientForDeletion(PacienteDto p) {
        this.selectedToDelete = p;
        delTargetLabel.setText(String.format(
                "Seleccionado: %s (%s) | Aplicadas: %d | Próximas: %d",
                p.nombreVisible(), p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()));
    }

    private void runSearch(
            JComboBox<String> modeBox,
            JTextField queryField,
            List<PacienteDto> targetList,
            DefaultTableModel targetModel) {
        if (!service.isConnected()) {
            return;
        }
        String query = queryField.getText();
        if (query == null || query.isBlank()) {
            JOptionPane.showMessageDialog(this, "Ingresa un nombre o fecha DD/MM/AAAA para buscar.", "Búsqueda", JOptionPane.WARNING_MESSAGE);
            return;
        }
        SearchCriteria criteria = modeBox.getSelectedIndex() == 1 ? SearchCriteria.BIRTH_DATE : SearchCriteria.NAME;
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Buscando pacientes...",
                () -> service.searchPatients(query, criteria),
                result -> {
                    targetList.clear();
                    targetList.addAll(result.data().items());
                    targetModel.setRowCount(0);
                    for (PacienteDto p : targetList) {
                        targetModel.addRow(new Object[]{
                                p.nombreVisible(), p.fechaNacimiento(), p.aplicadas().size(), p.proximas().size()
                        });
                    }
                    if (targetList.isEmpty()) {
                        JOptionPane.showMessageDialog(this, "No se encontraron coincidencias.", "Búsqueda", JOptionPane.INFORMATION_MESSAGE);
                    }
                },
                "Búsqueda completada");
    }

    private void stageVaccine() {
        try {
            String name = stagingVacNameField.getText();
            PacienteFileSerializer.validateVaccineName(name);
            LocalDate date = FechaParser.parse(stagingVacDateField.getText());
            TipoVacuna tipo = (TipoVacuna) stagingTypeBox.getSelectedItem();
            VacunaDto dto = new VacunaDto(name.trim(), FechaParser.format(date));
            if (tipo == TipoVacuna.APLICADA) {
                stagedApplied.add(dto);
                stagedChipsPanel.add(new BadgeChip(
                        dto.nombre() + " | " + dto.fecha(),
                        CatppuccinPalette::sapphire, false, 10, c -> VectorIcons.checkCircle(c, 13)));
            } else {
                stagedUpcoming.add(dto);
                stagedChipsPanel.add(new BadgeChip(
                        dto.nombre() + " | " + dto.fecha(),
                        CatppuccinPalette::peach, false, 10, c -> VectorIcons.clock(c, 13)));
            }
            stagingVacNameField.setText("");
            stagedChipsPanel.revalidate();
            stagedChipsPanel.repaint();
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Vacuna inválida", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void clearStagedVaccines() {
        stagedApplied.clear();
        stagedUpcoming.clear();
        stagedChipsPanel.removeAll();
        stagedChipsPanel.revalidate();
        stagedChipsPanel.repaint();
    }

    private void submitNewPatient() {
        if (!service.isConnected()) {
            return;
        }
        try {
            String storageName = NombreFormato.toStorageName(
                    newFirstNamesField.getText(),
                    newFirstSurnameField.getText(),
                    newSecondSurnameField.getText());
            PacienteFileSerializer.validatePatientName(storageName);
            LocalDate birth = FechaParser.parse(newBirthField.getText());
            AddPatientRequest req = new AddPatientRequest(
                    storageName,
                    FechaParser.format(birth),
                    List.copyOf(stagedApplied),
                    List.copyOf(stagedUpcoming));
            GuiHelpers.runAsync(
                    this,
                    service,
                    telemetryBar,
                    "Registrando nuevo paciente...",
                    () -> service.addPatient(req),
                    result -> {
                        newFirstNamesField.setText("");
                        newFirstSurnameField.setText("");
                        newSecondSurnameField.setText("");
                        clearStagedVaccines();
                        onDataMutated.run();
                        JOptionPane.showMessageDialog(
                                this,
                                "Paciente '" + result.data().paciente().nombreVisible()
                                        + "' registrado correctamente.\nTotal de pacientes: " + result.data().totalPatients(),
                                "Registro Exitoso",
                                JOptionPane.INFORMATION_MESSAGE);
                    },
                    "Paciente registrado");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submitUpdatePatient() {
        if (!service.isConnected()) {
            return;
        }
        if (selectedOriginalName == null || selectedOriginalName.isBlank()) {
            JOptionPane.showMessageDialog(this, "Busca y selecciona primero un paciente.", "Modificar", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            String storageNewName = NombreFormato.toStorageName(
                    editFirstNamesField.getText(),
                    editFirstSurnameField.getText(),
                    editSecondSurnameField.getText());
            PacienteFileSerializer.validatePatientName(storageNewName);
            LocalDate birth = FechaParser.parse(editNewBirthField.getText());
            UpdatePatientRequest req = new UpdatePatientRequest(
                    selectedOriginalName,
                    storageNewName,
                    FechaParser.format(birth));
            GuiHelpers.runAsync(
                    this,
                    service,
                    telemetryBar,
                    "Actualizando datos del paciente...",
                    () -> service.updatePatient(req),
                    result -> {
                        loadPatientIntoEditor(result.data().paciente());
                        onDataMutated.run();
                        JOptionPane.showMessageDialog(
                                this,
                                "Paciente '" + result.data().paciente().nombreVisible()
                                        + "' actualizado conservando su posición en pacientes.txt.",
                                "Actualización Exitosa",
                                JOptionPane.INFORMATION_MESSAGE);
                    },
                    "Paciente actualizado");
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Validación", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void submitDeletePatient() {
        if (!service.isConnected()) {
            return;
        }
        if (selectedToDelete == null) {
            JOptionPane.showMessageDialog(this, "Busca y selecciona primero un paciente a eliminar.", "Eliminar", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(
                this,
                "¿Seguro que deseas eliminar permanentemente el expediente de '" + selectedToDelete.nombreVisible() + "'?",
                "Confirmar Eliminación",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        String targetName = selectedToDelete.nombreVisible();
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Eliminando paciente...",
                () -> service.deletePatient(targetName),
                result -> {
                    selectedToDelete = null;
                    delTargetLabel.setText("Paciente eliminado.");
                    delResults.clear();
                    delResultsModel.setRowCount(0);
                    onDataMutated.run();
                    JOptionPane.showMessageDialog(
                            this,
                            "Paciente '" + result.data().deletedPaciente().nombreVisible()
                                    + "' eliminado.\nRestantes: " + result.data().totalPatients(),
                            "Eliminación Exitosa",
                            JOptionPane.INFORMATION_MESSAGE);
                },
                "Paciente eliminado");
    }

    private static void addFormRow(JPanel panel, GridBagConstraints gbc, int row, String label, JComponent field) {
        gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 1; gbc.weightx = 0.0;
        JLabel lbl = new JLabel(label);
        lbl.setFont(ThemeManager.uiBoldFont().deriveFont(12.5f));
        panel.add(lbl, gbc);
        gbc.gridx = 1; gbc.weightx = 1.0;
        panel.add(field, gbc);
    }
}
