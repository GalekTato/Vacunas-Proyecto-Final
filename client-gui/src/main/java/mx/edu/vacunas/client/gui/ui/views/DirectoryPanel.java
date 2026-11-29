package mx.edu.vacunas.client.gui.ui.views;

import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.*;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.common.theme.CatppuccinPalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sección 1: Directorio de Pacientes (Completo 5 en 5, Solo Nombres y Consulta Detallada).
 */
public class DirectoryPanel extends JPanel {

    private final VacunasClientService service;
    private final ThreadTelemetryBar telemetryBar;
    private final Consumer<PacienteDto> onEditPatient;
    private final Consumer<String> onManageVaccines;
    private final Consumer<PacienteDto> onDeletePatient;

    private final JTabbedPane tabs = new JTabbedPane();
    private LocalDate workDate;

    // Tab 0: Completo 5 en 5
    private final DefaultTableModel paginatedModel;
    private final JTable paginatedTable;
    private final JLabel pageInfoLabel = new JLabel("Página 1 de 1");
    private final JButton prevBtn = new JButton("Anterior");
    private final JButton nextBtn = new JButton("Siguiente");
    private final JButton refreshPagBtn = GuiHelpers.createPrimaryButton("Actualizar");
    private final JLabel detailNameLabel = new JLabel("Seleccione un paciente");
    private final JLabel detailBirthLabel = new JLabel("Nacimiento: -");
    private final WrapPanel appliedChipsPanel = new WrapPanel(6, 6);
    private final WrapPanel upcomingChipsPanel = new WrapPanel(6, 6);
    private final JButton quickEditBtn = new JButton("Editar");
    private final JButton quickVacBtn = new JButton("Vacunas");
    private final JButton quickDeleteBtn = new JButton("Eliminar");
    private int currentPage = 1;
    private int totalPages = 1;
    private final List<PacienteDto> pageItems = new ArrayList<>();

    // Tab 1: Solo Nombres
    private final DefaultTableModel namesModel;
    private final JTable namesTable;
    private final JTextField namesFilterField = new JTextField(22);
    private final JLabel namesCountLabel = new JLabel("0 pacientes");
    private final List<String> allNames = new ArrayList<>();

    // Tab 2: Consulta Detallada
    private final JTextField searchDetailField = new JTextField(26);
    private final JLabel singleNameLabel = new JLabel("Busque un paciente escribiendo su nombre");
    private final JLabel singleMetaLabel = new JLabel("Nacimiento: -  |  Edad: -");
    private final WrapPanel singleAppliedChips = new WrapPanel(6, 6);
    private final WrapPanel singleUpcomingChips = new WrapPanel(6, 6);
    private PacienteDto lastSinglePatient;

    public DirectoryPanel(
            VacunasClientService service,
            ThreadTelemetryBar telemetryBar,
            SuggestionCatalog suggestionCatalog,
            LocalDate initialWorkDate,
            Consumer<PacienteDto> onEditPatient,
            Consumer<String> onManageVaccines,
            Consumer<PacienteDto> onDeletePatient) {
        this.service = service;
        this.telemetryBar = telemetryBar;
        this.workDate = initialWorkDate;
        this.onEditPatient = onEditPatient;
        this.onManageVaccines = onManageVaccines;
        this.onDeletePatient = onDeletePatient;

        setLayout(new BorderLayout(16, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(18, 18, 18, 18));

        JPanel titleStack = new JPanel(new GridLayout(2, 1, 0, 2));
        titleStack.setOpaque(false);
        JLabel title = new JLabel("Directorio de Pacientes");
        title.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        JLabel subtitle = new JLabel("Listado alfabético de nombres, vista paginada 5 en 5 y expediente clínico detallado");
        subtitle.setFont(ThemeManager.uiFont().deriveFont(12.5f));
        titleStack.add(title);
        titleStack.add(subtitle);
        add(titleStack, BorderLayout.NORTH);

        // --- TAB 0: Completo (5 en 5) ---
        paginatedModel = new DefaultTableModel(
                new String[]{"#", "Nombre del Paciente", "Nacimiento", "Aplicadas", "Próximas"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        paginatedTable = GuiHelpers.createStyledTable(paginatedModel);
        paginatedTable.getColumnModel().getColumn(0).setMaxWidth(48);
        paginatedTable.getColumnModel().getColumn(2).setPreferredWidth(105);
        paginatedTable.getColumnModel().getColumn(3).setMaxWidth(90);
        paginatedTable.getColumnModel().getColumn(4).setMaxWidth(90);
        paginatedTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedDetail();
            }
        });

        RoundedCardPanel tableCard = new RoundedCardPanel(new BorderLayout(0, 12));
        JPanel pagTopBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        pagTopBar.setOpaque(false);
        refreshPagBtn.addActionListener(e -> loadPage(currentPage));
        pagTopBar.add(refreshPagBtn);
        tableCard.add(pagTopBar, BorderLayout.NORTH);

        JScrollPane pagScroll = new JScrollPane(paginatedTable);
        pagScroll.setBorder(BorderFactory.createEmptyBorder());
        tableCard.add(pagScroll, BorderLayout.CENTER);

        JPanel pager = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 4));
        pager.setOpaque(false);
        pageInfoLabel.setFont(ThemeManager.uiBoldFont());
        prevBtn.addActionListener(e -> {
            if (currentPage > 1) {
                loadPage(currentPage - 1);
            }
        });
        nextBtn.addActionListener(e -> {
            if (currentPage < totalPages) {
                loadPage(currentPage + 1);
            }
        });
        pager.add(prevBtn);
        pager.add(pageInfoLabel);
        pager.add(nextBtn);
        tableCard.add(pager, BorderLayout.SOUTH);

        RoundedCardPanel detailCard = buildPaginatedDetailCard();
        JPanel tab0Panel = new JPanel(new BorderLayout(16, 0));
        tab0Panel.setOpaque(false);
        tab0Panel.setBorder(new EmptyBorder(10, 0, 0, 0));
        tab0Panel.add(tableCard, BorderLayout.CENTER);
        tab0Panel.add(detailCard, BorderLayout.EAST);

        // --- TAB 1: Solo Nombres ---
        namesModel = new DefaultTableModel(new String[]{"#", "Nombre Completo del Paciente"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        namesTable = GuiHelpers.createStyledTable(namesModel);
        namesTable.getColumnModel().getColumn(0).setMaxWidth(56);

        RoundedCardPanel namesCard = new RoundedCardPanel(new BorderLayout(0, 12));
        JPanel namesToolbar = new JPanel(new BorderLayout(8, 0));
        namesToolbar.setOpaque(false);
        JPanel namesFilterLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        namesFilterLeft.setOpaque(false);
        namesFilterLeft.add(new JLabel("Filtrar:"));
        namesFilterLeft.add(namesFilterField);
        namesCountLabel.setFont(ThemeManager.uiBoldFont());
        namesFilterLeft.add(namesCountLabel);

        JPanel namesActionsRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        namesActionsRight.setOpaque(false);
        JButton inspectNameBtn = new JButton("Ver Detalle");
        inspectNameBtn.addActionListener(e -> openSelectedNameDetail());
        JButton reloadNamesBtn = GuiHelpers.createPrimaryButton("Actualizar Nombres");
        reloadNamesBtn.addActionListener(e -> loadNames());
        namesActionsRight.add(inspectNameBtn);
        namesActionsRight.add(reloadNamesBtn);

        namesToolbar.add(namesFilterLeft, BorderLayout.WEST);
        namesToolbar.add(namesActionsRight, BorderLayout.EAST);
        namesCard.add(namesToolbar, BorderLayout.NORTH);

        JScrollPane namesScroll = new JScrollPane(namesTable);
        namesScroll.setBorder(BorderFactory.createEmptyBorder());
        namesCard.add(namesScroll, BorderLayout.CENTER);

        namesFilterField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filterNamesLocally(); }
            @Override public void removeUpdate(DocumentEvent e) { filterNamesLocally(); }
            @Override public void changedUpdate(DocumentEvent e) { filterNamesLocally(); }
        });

        JPanel tab1Panel = new JPanel(new BorderLayout());
        tab1Panel.setOpaque(false);
        tab1Panel.setBorder(new EmptyBorder(10, 0, 0, 0));
        tab1Panel.add(namesCard, BorderLayout.CENTER);

        // --- TAB 2: Consulta Detallada ---
        JPanel tab2Panel = buildSingleDetailTab(suggestionCatalog);

        tabs.addTab("Completo (5 en 5)", tab0Panel);
        tabs.addTab("Solo Nombres", tab1Panel);
        tabs.addTab("Consulta Detallada", tab2Panel);
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedIndex() == 1 && allNames.isEmpty() && service.isConnected()) {
                loadNames();
            }
        });
        add(tabs, BorderLayout.CENTER);

        Runnable applyColors = () -> {
            CatppuccinPalette p = ThemeManager.palette();
            subtitle.setForeground(ThemeManager.color(p.subtext0()));
            detailBirthLabel.setForeground(ThemeManager.color(p.subtext0()));
            singleMetaLabel.setForeground(ThemeManager.color(p.subtext0()));
            namesCountLabel.setForeground(ThemeManager.color(p.sapphire()));

            Color fg = ThemeManager.color(p.text());
            prevBtn.setIcon(VectorIcons.chevronLeft(fg, 14));
            nextBtn.setIcon(VectorIcons.chevronRight(fg, 14));
            nextBtn.setHorizontalTextPosition(SwingConstants.LEFT);
            quickEditBtn.setIcon(VectorIcons.edit(fg, 14));
            quickVacBtn.setIcon(VectorIcons.syringe(fg, 14));
            quickDeleteBtn.setIcon(VectorIcons.trash(ThemeManager.color(p.red()), 14));
            quickDeleteBtn.setForeground(ThemeManager.color(p.red()));
        };
        applyColors.run();
        ThemeManager.addListener((m, p) -> applyColors.run());
    }

    private RoundedCardPanel buildPaginatedDetailCard() {
        RoundedCardPanel detailCard = new RoundedCardPanel(new BorderLayout(0, 12));
        detailCard.setPreferredSize(new Dimension(380, 0));

        detailNameLabel.setFont(ThemeManager.uiBoldFont().deriveFont(16f));
        detailBirthLabel.setFont(ThemeManager.monoFont().deriveFont(12.5f));

        JPanel detailHeader = new JPanel(new BorderLayout(0, 8));
        detailHeader.setOpaque(false);
        JPanel nameAndBirth = new JPanel(new GridLayout(2, 1, 0, 4));
        nameAndBirth.setOpaque(false);
        nameAndBirth.add(detailNameLabel);
        nameAndBirth.add(detailBirthLabel);
        detailHeader.add(nameAndBirth, BorderLayout.NORTH);

        JPanel quickBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        quickBar.setOpaque(false);
        quickEditBtn.addActionListener(e -> {
            PacienteDto sel = selectedPaginatedPatient();
            if (sel != null) {
                onEditPatient.accept(sel);
            }
        });
        quickVacBtn.addActionListener(e -> {
            PacienteDto sel = selectedPaginatedPatient();
            if (sel != null) {
                onManageVaccines.accept(sel.nombreVisible());
            }
        });
        quickDeleteBtn.addActionListener(e -> {
            PacienteDto sel = selectedPaginatedPatient();
            if (sel != null) {
                onDeletePatient.accept(sel);
            }
        });
        quickBar.add(quickEditBtn);
        quickBar.add(quickVacBtn);
        quickBar.add(quickDeleteBtn);
        detailHeader.add(quickBar, BorderLayout.SOUTH);
        detailCard.add(detailHeader, BorderLayout.NORTH);

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        JLabel appliedHdr = new JLabel("Vacunas Aplicadas");
        appliedHdr.setFont(ThemeManager.uiBoldFont().deriveFont(13f));
        appliedHdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        appliedChipsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel upcomingHdr = new JLabel("Vacunas Próximas");
        upcomingHdr.setFont(ThemeManager.uiBoldFont().deriveFont(13f));
        upcomingHdr.setAlignmentX(Component.LEFT_ALIGNMENT);
        upcomingChipsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);

        ThemeManager.addListener((m, p) -> {
            appliedHdr.setForeground(ThemeManager.color(p.sapphire()));
            upcomingHdr.setForeground(ThemeManager.color(p.peach()));
        });
        appliedHdr.setForeground(ThemeManager.color(ThemeManager.palette().sapphire()));
        upcomingHdr.setForeground(ThemeManager.color(ThemeManager.palette().peach()));

        stack.add(appliedHdr);
        stack.add(Box.createVerticalStrut(6));
        stack.add(appliedChipsPanel);
        stack.add(Box.createVerticalStrut(14));
        stack.add(upcomingHdr);
        stack.add(Box.createVerticalStrut(6));
        stack.add(upcomingChipsPanel);

        JScrollPane detailScroll = new JScrollPane(stack);
        detailScroll.setBorder(BorderFactory.createEmptyBorder());
        detailScroll.setOpaque(false);
        detailScroll.getViewport().setOpaque(false);
        detailCard.add(detailScroll, BorderLayout.CENTER);
        return detailCard;
    }

    private JPanel buildSingleDetailTab(SuggestionCatalog suggestionCatalog) {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(10, 0, 0, 0));

        RoundedCardPanel searchBar = new RoundedCardPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        JButton searchBtn = GuiHelpers.createPrimaryButton("Consultar Expediente");
        searchBtn.addActionListener(e -> querySinglePatient(searchDetailField.getText()));
        searchDetailField.addActionListener(e -> querySinglePatient(searchDetailField.getText()));
        AutoSuggestSupport.install(searchDetailField, suggestionCatalog::patientNames, this::querySinglePatient);
        searchBar.add(new JLabel("Paciente (escribe para ver sugerencias):"));
        searchBar.add(searchDetailField);
        searchBar.add(searchBtn);
        panel.add(searchBar, BorderLayout.NORTH);

        RoundedCardPanel card = new RoundedCardPanel(new BorderLayout(0, 14));
        JPanel hdr = new JPanel(new BorderLayout(8, 6));
        hdr.setOpaque(false);
        singleNameLabel.setFont(ThemeManager.uiBoldFont().deriveFont(18f));
        singleMetaLabel.setFont(ThemeManager.monoFont().deriveFont(13f));

        JPanel hdrText = new JPanel(new GridLayout(2, 1, 0, 4));
        hdrText.setOpaque(false);
        hdrText.add(singleNameLabel);
        hdrText.add(singleMetaLabel);

        JPanel hdrBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        hdrBtns.setOpaque(false);
        JButton editSingleBtn = new JButton("Editar Paciente");
        JButton vacSingleBtn = new JButton("Gestionar Vacunas");
        editSingleBtn.addActionListener(e -> {
            if (lastSinglePatient != null) {
                onEditPatient.accept(lastSinglePatient);
            }
        });
        vacSingleBtn.addActionListener(e -> {
            if (lastSinglePatient != null) {
                onManageVaccines.accept(lastSinglePatient.nombreVisible());
            }
        });
        hdrBtns.add(editSingleBtn);
        hdrBtns.add(vacSingleBtn);

        hdr.add(hdrText, BorderLayout.WEST);
        hdr.add(hdrBtns, BorderLayout.EAST);
        card.add(hdr, BorderLayout.NORTH);

        JPanel cols = new JPanel(new GridLayout(1, 2, 16, 0));
        cols.setOpaque(false);

        JPanel leftCol = new JPanel(new BorderLayout(0, 8));
        leftCol.setOpaque(false);
        JLabel leftLbl = new JLabel("Vacunas Aplicadas");
        leftLbl.setFont(ThemeManager.uiBoldFont().deriveFont(14f));
        JScrollPane leftScroll = new JScrollPane(singleAppliedChips);
        leftScroll.setBorder(BorderFactory.createEmptyBorder());
        leftScroll.setOpaque(false);
        leftScroll.getViewport().setOpaque(false);
        leftCol.add(leftLbl, BorderLayout.NORTH);
        leftCol.add(leftScroll, BorderLayout.CENTER);

        JPanel rightCol = new JPanel(new BorderLayout(0, 8));
        rightCol.setOpaque(false);
        JLabel rightLbl = new JLabel("Vacunas Próximas");
        rightLbl.setFont(ThemeManager.uiBoldFont().deriveFont(14f));
        JScrollPane rightScroll = new JScrollPane(singleUpcomingChips);
        rightScroll.setBorder(BorderFactory.createEmptyBorder());
        rightScroll.setOpaque(false);
        rightScroll.getViewport().setOpaque(false);
        rightCol.add(rightLbl, BorderLayout.NORTH);
        rightCol.add(rightScroll, BorderLayout.CENTER);

        cols.add(leftCol);
        cols.add(rightCol);
        card.add(cols, BorderLayout.CENTER);
        panel.add(card, BorderLayout.CENTER);

        ThemeManager.addListener((m, p) -> {
            leftLbl.setForeground(ThemeManager.color(p.sapphire()));
            rightLbl.setForeground(ThemeManager.color(p.peach()));
        });
        leftLbl.setForeground(ThemeManager.color(ThemeManager.palette().sapphire()));
        rightLbl.setForeground(ThemeManager.color(ThemeManager.palette().peach()));

        return panel;
    }

    public void setWorkDate(LocalDate workDate) {
        this.workDate = workDate;
    }

    public void reloadCurrent() {
        if (!service.isConnected()) {
            return;
        }
        int idx = tabs.getSelectedIndex();
        if (idx == 1) {
            loadNames();
        } else if (idx == 2 && lastSinglePatient != null) {
            querySinglePatient(lastSinglePatient.nombreVisible());
        } else {
            loadPage(currentPage);
        }
    }

    public void loadPage(int page) {
        if (!service.isConnected()) {
            telemetryBar.setStatusMessage("Sin conexión al servidor.", true);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Cargando directorio de pacientes...",
                () -> service.listPatientsPaginated(page, 5),
                result -> {
                    PaginatedPatientsResponse data = result.data();
                    currentPage = data.page();
                    totalPages = Math.max(1, data.totalPages());
                    pageItems.clear();
                    pageItems.addAll(data.items());

                    paginatedModel.setRowCount(0);
                    int startIdx = (data.page() - 1) * data.pageSize();
                    for (int i = 0; i < data.items().size(); i++) {
                        PacienteDto p = data.items().get(i);
                        paginatedModel.addRow(new Object[]{
                                startIdx + i + 1,
                                p.nombreVisible(),
                                p.fechaNacimiento(),
                                p.aplicadas().size(),
                                p.proximas().size()
                        });
                    }

                    if (data.totalPatients() == 0) {
                        pageInfoLabel.setText("Sin pacientes registrados");
                    } else {
                        int endIdx = startIdx + data.items().size();
                        pageInfoLabel.setText(String.format(
                                "Página %d de %d (%d-%d de %d pacientes)",
                                data.page(), data.totalPages(), startIdx + 1, endIdx, data.totalPatients()));
                    }
                    prevBtn.setEnabled(currentPage > 1);
                    nextBtn.setEnabled(currentPage < totalPages);

                    if (!pageItems.isEmpty()) {
                        paginatedTable.setRowSelectionInterval(0, 0);
                    } else {
                        clearPaginatedDetail();
                    }
                },
                "Directorio actualizado");
    }

    private void loadNames() {
        if (!service.isConnected()) {
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Obteniendo listado alfabético de nombres...",
                service::listPatientNames,
                result -> {
                    allNames.clear();
                    allNames.addAll(result.data().names());
                    filterNamesLocally();
                },
                "Listado de nombres actualizado");
    }

    private void filterNamesLocally() {
        String filter = namesFilterField.getText() == null ? "" : namesFilterField.getText().trim();
        namesModel.setRowCount(0);
        int count = 0;
        for (String name : allNames) {
            if (filter.isEmpty() || NombreFormato.matchesTokens(name, filter)) {
                count++;
                namesModel.addRow(new Object[]{count, name});
            }
        }
        namesCountLabel.setText(count + " de " + allNames.size() + " pacientes");
    }

    private void openSelectedNameDetail() {
        int row = namesTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        String name = (String) namesModel.getValueAt(row, 1);
        searchDetailField.setText(name);
        tabs.setSelectedIndex(2);
        querySinglePatient(name);
    }

    private void querySinglePatient(String name) {
        if (!service.isConnected()) {
            return;
        }
        if (name == null || name.isBlank()) {
            JOptionPane.showMessageDialog(this, "Ingresa el nombre del paciente.", "Consulta Detallada", JOptionPane.WARNING_MESSAGE);
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Consultando expediente clínico...",
                () -> service.getPatientDetail(name, workDate),
                result -> {
                    PatientDetailResponse data = result.data();
                    lastSinglePatient = data.paciente();
                    singleNameLabel.setText(data.paciente().nombreVisible());
                    singleMetaLabel.setText(String.format(
                            "Nacimiento: %s  |  Edad al %s: %d años",
                            data.paciente().fechaNacimiento(),
                            FechaParser.format(workDate),
                            data.edad()));
                    populateVaccineChips(singleAppliedChips, singleUpcomingChips, data.paciente());
                },
                "Expediente cargado");
    }

    private PacienteDto selectedPaginatedPatient() {
        int row = paginatedTable.getSelectedRow();
        if (row < 0 || row >= pageItems.size()) {
            return null;
        }
        return pageItems.get(row);
    }

    private void updateSelectedDetail() {
        PacienteDto p = selectedPaginatedPatient();
        if (p == null) {
            return;
        }
        detailNameLabel.setText("<html>" + p.nombreVisible() + "</html>");
        detailBirthLabel.setText("Nacimiento: " + p.fechaNacimiento());
        populateVaccineChips(appliedChipsPanel, upcomingChipsPanel, p);
    }

    private void clearPaginatedDetail() {
        detailNameLabel.setText("Sin selección");
        detailBirthLabel.setText("Nacimiento: -");
        appliedChipsPanel.removeAll();
        upcomingChipsPanel.removeAll();
        appliedChipsPanel.revalidate();
        upcomingChipsPanel.revalidate();
    }

    private static void populateVaccineChips(WrapPanel appliedPanel, WrapPanel upcomingPanel, PacienteDto p) {
        appliedPanel.removeAll();
        if (p.aplicadas().isEmpty()) {
            appliedPanel.add(new BadgeChip("Ninguna registrada", CatppuccinPalette::subtext0));
        } else {
            for (VacunaDto v : p.aplicadas()) {
                appliedPanel.add(new BadgeChip(
                        v.nombre() + " | " + v.fecha(),
                        CatppuccinPalette::sapphire,
                        false,
                        10,
                        c -> VectorIcons.checkCircle(c, 13)));
            }
        }

        upcomingPanel.removeAll();
        if (p.proximas().isEmpty()) {
            upcomingPanel.add(new BadgeChip("Ninguna programada", CatppuccinPalette::subtext0));
        } else {
            for (VacunaDto v : p.proximas()) {
                upcomingPanel.add(new BadgeChip(
                        v.nombre() + " | " + v.fecha(),
                        CatppuccinPalette::peach,
                        false,
                        10,
                        c -> VectorIcons.clock(c, 13)));
            }
        }

        appliedPanel.revalidate();
        appliedPanel.repaint();
        upcomingPanel.revalidate();
        upcomingPanel.repaint();
    }
}
