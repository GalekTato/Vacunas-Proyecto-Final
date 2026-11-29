package mx.edu.vacunas.client.gui.ui;

import com.formdev.flatlaf.FlatClientProperties;
import mx.edu.vacunas.client.core.ClientConfig;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.components.GuiHelpers;
import mx.edu.vacunas.client.gui.ui.components.RoundedCardPanel;
import mx.edu.vacunas.client.gui.ui.components.SuggestionCatalog;
import mx.edu.vacunas.client.gui.ui.components.ThreadTelemetryBar;
import mx.edu.vacunas.client.gui.ui.components.VectorIcons;
import mx.edu.vacunas.client.gui.ui.views.*;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.dto.ServerStatusResponse;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Dashboard principal moderno (Swing + FlatLaf + Catppuccin Sapphire/Peach).
 * Organiza las 14 funcionalidades clínicas en 5 secciones naturales.
 */
public class DashboardFrame extends JFrame {

    private static final String CARD_DIRECTORY = "DIRECTORY";
    private static final String CARD_PATIENTS = "PATIENTS";
    private static final String CARD_VACCINES = "VACCINES";
    private static final String CARD_QUERIES = "QUERIES";
    private static final String CARD_STATS = "STATS";

    private final VacunasClientService service;
    private final SuggestionCatalog suggestionCatalog = new SuggestionCatalog();
    private final ThreadTelemetryBar telemetryBar = new ThreadTelemetryBar();

    private final JPanel headerPanel;
    private final JPanel sidebarPanel;
    private final JPanel contentPanel;
    private final CardLayout cardLayout = new CardLayout();

    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField globalDateField;
    private final JButton connectBtn;
    private final JButton themeToggleBtn;

    private final JLabel healthBadgeLabel = new JLabel("Desconectado");
    private final JLabel serverStatsLabel = new JLabel("Sin consultar");
    private final JButton pingBtn = new JButton("Actualizar Salud");
    private final Map<String, NavItem> navItems = new LinkedHashMap<>();
    private String activeCard = CARD_DIRECTORY;

    private final DirectoryPanel directoryPanel;
    private final PatientManagementPanel patientPanel;
    private final VaccineManagementPanel vaccinePanel;
    private final QueriesAgendaPanel queriesPanel;
    private final StatisticsPanel statsPanel;

    private record NavItem(JButton button, Function<Color, Icon> iconBuilder) {
    }

    public DashboardFrame(ClientConfig config, VacunasClientService service) {
        super("Clínica de Vacunas Pediátricas (" + config.clientName() + ")");
        this.service = service;

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1140, 760));
        setSize(1300, 840);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        // Header
        headerPanel = new JPanel(new BorderLayout(16, 0));
        JPanel brandBox = new JPanel(new GridLayout(2, 1));
        brandBox.setOpaque(false);
        JLabel appTitle = new JLabel("Clínica de Vacunas Pediátricas");
        appTitle.setFont(ThemeManager.uiBoldFont().deriveFont(16f));
        JLabel appSubtitle = new JLabel("Sistema Distribuido TCP · " + config.clientName());
        appSubtitle.setFont(ThemeManager.uiFont().deriveFont(12f));
        brandBox.add(appTitle);
        brandBox.add(appSubtitle);

        JPanel controlsBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        controlsBar.setOpaque(false);
        hostField = new JTextField(config.host(), 12);
        portField = new JTextField(String.valueOf(config.port()), 5);
        globalDateField = new JTextField(FechaParser.format(config.workDate()), 9);
        globalDateField.setFont(ThemeManager.monoFont().deriveFont(12.5f));
        connectBtn = GuiHelpers.createPrimaryButton("Conectar");
        JButton applyDateBtn = new JButton("Aplicar Fecha");
        themeToggleBtn = new JButton();
        themeToggleBtn.setIconTextGap(8);
        themeToggleBtn.setToolTipText("Cambiar entre Catppuccin Mocha (Oscuro) y Latte (Claro)");

        connectBtn.addActionListener(e -> connectOrReconnect());
        applyDateBtn.addActionListener(e -> propagateGlobalDate());
        themeToggleBtn.addActionListener(e -> ThemeManager.toggleTheme());

        controlsBar.add(new JLabel("Host:"));
        controlsBar.add(hostField);
        controlsBar.add(new JLabel("Puerto:"));
        controlsBar.add(portField);
        controlsBar.add(connectBtn);
        controlsBar.add(Box.createHorizontalStrut(8));
        controlsBar.add(new JLabel("Fecha Trabajo:"));
        controlsBar.add(globalDateField);
        controlsBar.add(applyDateBtn);
        controlsBar.add(Box.createHorizontalStrut(8));
        controlsBar.add(themeToggleBtn);

        headerPanel.add(brandBox, BorderLayout.WEST);
        headerPanel.add(controlsBar, BorderLayout.CENTER);
        add(headerPanel, BorderLayout.NORTH);

        // Vistas de las 5 secciones naturales
        patientPanel = new PatientManagementPanel(service, telemetryBar, suggestionCatalog, config.workDate(), () -> {
            directoryPanelRef().loadPage(1);
            suggestionCatalog.refreshAsync(service);
            refreshServerStatusQuietly();
        });
        vaccinePanel = new VaccineManagementPanel(service, telemetryBar, suggestionCatalog, config.workDate(), () -> {
            directoryPanelRef().loadPage(1);
            suggestionCatalog.refreshAsync(service);
            refreshServerStatusQuietly();
        });
        directoryPanel = new DirectoryPanel(
                service,
                telemetryBar,
                suggestionCatalog,
                config.workDate(),
                p -> {
                    switchCard(CARD_PATIENTS);
                    patientPanel.openForEdit(p);
                },
                patientName -> {
                    switchCard(CARD_VACCINES);
                    vaccinePanel.openForPatient(patientName);
                },
                p -> {
                    switchCard(CARD_PATIENTS);
                    patientPanel.openForDelete(p);
                });
        queriesPanel = new QueriesAgendaPanel(service, telemetryBar, suggestionCatalog, config.workDate());
        statsPanel = new StatisticsPanel(service, telemetryBar, suggestionCatalog, config.workDate());

        contentPanel = new JPanel(cardLayout);
        contentPanel.add(directoryPanel, CARD_DIRECTORY);
        contentPanel.add(patientPanel, CARD_PATIENTS);
        contentPanel.add(vaccinePanel, CARD_VACCINES);
        contentPanel.add(queriesPanel, CARD_QUERIES);
        contentPanel.add(statsPanel, CARD_STATS);
        add(contentPanel, BorderLayout.CENTER);

        // Sidebar
        sidebarPanel = new JPanel(new BorderLayout(0, 12));
        sidebarPanel.setPreferredSize(new Dimension(255, 0));

        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));

        addNavButton(navList, CARD_DIRECTORY, "Directorio de Pacientes", c -> VectorIcons.users(c, 16));
        addNavButton(navList, CARD_PATIENTS, "Gestión de Pacientes", c -> VectorIcons.userCog(c, 16));
        addNavButton(navList, CARD_VACCINES, "Gestión de Vacunas", c -> VectorIcons.syringe(c, 16));
        addNavButton(navList, CARD_QUERIES, "Consultas y Agenda", c -> VectorIcons.calendar(c, 16));
        addNavButton(navList, CARD_STATS, "Estadísticas", c -> VectorIcons.chart(c, 16));

        RoundedCardPanel pingCard = new RoundedCardPanel(
                new BorderLayout(0, 8), RoundedCardPanel.SurfaceRole.SURFACE0, 12, 12);
        JPanel pingHeader = new JPanel(new BorderLayout());
        pingHeader.setOpaque(false);
        JLabel pingTitle = new JLabel("Salud del Servidor");
        pingTitle.setFont(ThemeManager.uiBoldFont().deriveFont(12.5f));
        healthBadgeLabel.setFont(ThemeManager.monoFont().deriveFont(Font.BOLD, 11.5f));
        healthBadgeLabel.setIconTextGap(6);
        pingHeader.add(pingTitle, BorderLayout.WEST);
        pingHeader.add(healthBadgeLabel, BorderLayout.EAST);

        serverStatsLabel.setFont(ThemeManager.uiFont().deriveFont(11.5f));
        pingBtn.addActionListener(e -> refreshServerStatus());
        pingCard.add(pingHeader, BorderLayout.NORTH);
        pingCard.add(serverStatsLabel, BorderLayout.CENTER);
        pingCard.add(pingBtn, BorderLayout.SOUTH);

        sidebarPanel.add(navList, BorderLayout.NORTH);
        sidebarPanel.add(pingCard, BorderLayout.SOUTH);
        add(sidebarPanel, BorderLayout.WEST);

        // Barra inferior de telemetría
        add(telemetryBar, BorderLayout.SOUTH);

        applyThemeColors(appTitle, appSubtitle, ThemeManager.currentMode(), ThemeManager.palette());
        ThemeManager.addListener((m, p) -> applyThemeColors(appTitle, appSubtitle, m, p));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                Thread.ofPlatform().daemon(true).name("client-close").start(service::close);
            }
        });

        SwingUtilities.invokeLater(this::connectOrReconnect);
    }

    private DirectoryPanel directoryPanelRef() {
        return directoryPanel;
    }

    private void addNavButton(
            JPanel container,
            String cardKey,
            String label,
            Function<Color, Icon> iconBuilder) {
        JButton btn = new JButton(label);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setIconTextGap(10);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        btn.setPreferredSize(new Dimension(225, 44));
        btn.setFont(ThemeManager.uiBoldFont().deriveFont(13f));
        btn.putClientProperty(FlatClientProperties.STYLE, "arc: 12");
        btn.addActionListener(e -> switchCard(cardKey));
        navItems.put(cardKey, new NavItem(btn, iconBuilder));
        container.add(btn);
        container.add(Box.createVerticalStrut(8));
    }

    private void switchCard(String cardKey) {
        this.activeCard = cardKey;
        cardLayout.show(contentPanel, cardKey);
        updateNavHighlights();
        if (!service.isConnected()) {
            return;
        }
        switch (cardKey) {
            case CARD_DIRECTORY -> directoryPanel.reloadCurrent();
            case CARD_QUERIES -> queriesPanel.reloadCurrent();
            case CARD_STATS -> statsPanel.calculateLastWeek();
            default -> {
            }
        }
    }

    private void propagateGlobalDate() {
        try {
            LocalDate date = FechaParser.parse(globalDateField.getText());
            directoryPanel.setWorkDate(date);
            vaccinePanel.setWorkDate(date);
            queriesPanel.setWorkDate(date);
            statsPanel.setWorkDate(date);
            switchCard(activeCard);
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Fecha inválida", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void connectOrReconnect() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Puerto fuera de rango");
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Puerto inválido (1..65535)", "Conexión", JOptionPane.WARNING_MESSAGE);
            return;
        }

        telemetryBar.setBusy("Conectando a " + host + ":" + port + "...");
        new SwingWorker<ServiceResult<ServerStatusResponse>, Void>() {
            @Override
            protected ServiceResult<ServerStatusResponse> doInBackground() {
                service.connect(host, port);
                return service.ping();
            }

            @Override
            protected void done() {
                try {
                    ServiceResult<ServerStatusResponse> pingRes = get();
                    telemetryBar.setConnectionStatus(true, host + ":" + port);
                    telemetryBar.updateFromResult(pingRes, "Conectado al servidor central");
                    connectBtn.setText("Reconectar");
                    updateServerHealth(pingRes);
                    suggestionCatalog.refreshAsync(service);
                    switchCard(activeCard);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    telemetryBar.setConnectionStatus(false, host + ":" + port);
                    telemetryBar.setStatusMessage("Sin conexión: " + cause.getMessage(), true);
                    setHealthDisconnected();
                }
            }
        }.execute();
    }

    private void refreshServerStatus() {
        if (!service.isConnected()) {
            connectOrReconnect();
            return;
        }
        GuiHelpers.runAsync(
                this,
                service,
                telemetryBar,
                "Consultando salud del servidor...",
                service::ping,
                this::updateServerHealth,
                "Salud del servidor actualizada");
    }

    private void refreshServerStatusQuietly() {
        if (!service.isConnected()) {
            return;
        }
        new SwingWorker<ServiceResult<ServerStatusResponse>, Void>() {
            @Override
            protected ServiceResult<ServerStatusResponse> doInBackground() {
                return service.ping();
            }

            @Override
            protected void done() {
                try {
                    updateServerHealth(get());
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void updateServerHealth(ServiceResult<ServerStatusResponse> res) {
        ServerStatusResponse s = res.data();
        long ms = res.meta() != null ? res.meta().durationMs() : 0L;
        CatppuccinPalette p = ThemeManager.palette();
        Color green = ThemeManager.color(p.green());
        healthBadgeLabel.setIcon(VectorIcons.statusDot(green, 12));
        healthBadgeLabel.setForeground(green);
        healthBadgeLabel.setText(ms + " ms");
        serverStatsLabel.setText(String.format(
                "<html>Pacientes: <b>%d</b><br/>Clientes activos: <b>%d / %d</b><br/>Pool interno: <b>%d hilos</b><br/>Operaciones: <b>%d</b> (L:%d / E:%d)</html>",
                s.totalPatients(), s.activeClients(), s.maxClients(), s.workerPoolSize(),
                s.totalRequests(), s.readRequests(), s.writeRequests()));
    }

    private void setHealthDisconnected() {
        Color red = ThemeManager.color(ThemeManager.palette().red());
        healthBadgeLabel.setIcon(VectorIcons.statusDot(red, 12));
        healthBadgeLabel.setForeground(red);
        healthBadgeLabel.setText("Offline");
        serverStatsLabel.setText("<html>Sin conexión<br/>Verifique el servidor central</html>");
    }

    private void applyThemeColors(JLabel appTitle, JLabel appSubtitle, ThemeMode mode, CatppuccinPalette p) {
        headerPanel.setBackground(ThemeManager.color(p.mantle()));
        headerPanel.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 1, 0, ThemeManager.color(p.surface1())),
                new EmptyBorder(10, 18, 10, 18)));
        sidebarPanel.setBackground(ThemeManager.color(p.mantle()));
        sidebarPanel.setBorder(new CompoundBorder(
                new MatteBorder(0, 0, 0, 1, ThemeManager.color(p.surface1())),
                new EmptyBorder(16, 14, 16, 14)));
        contentPanel.setBackground(ThemeManager.color(p.base()));
        appTitle.setForeground(ThemeManager.color(p.sapphire()));
        appSubtitle.setForeground(ThemeManager.color(p.subtext0()));
        serverStatsLabel.setForeground(ThemeManager.color(p.subtext0()));
        pingBtn.setIcon(VectorIcons.refresh(ThemeManager.color(p.text()), 14));

        if (mode == ThemeMode.MOCHA) {
            themeToggleBtn.setText("Mocha");
            themeToggleBtn.setIcon(VectorIcons.moon(ThemeManager.color(p.sapphire()), 15));
        } else {
            themeToggleBtn.setText("Latte");
            themeToggleBtn.setIcon(VectorIcons.sun(ThemeManager.color(p.peach()), 15));
        }

        if (service.isConnected()) {
            Color green = ThemeManager.color(p.green());
            healthBadgeLabel.setIcon(VectorIcons.statusDot(green, 12));
            healthBadgeLabel.setForeground(green);
        } else {
            setHealthDisconnected();
        }
        updateNavHighlights();
    }

    private void updateNavHighlights() {
        ThemeMode mode = ThemeManager.currentMode();
        CatppuccinPalette p = ThemeManager.palette();
        Color activeFg = ThemeManager.color(mode == ThemeMode.LATTE ? p.base() : p.crust());
        Color activeBg = ThemeManager.color(p.sapphire());
        Color inactiveFg = ThemeManager.color(p.text());
        Color inactiveBg = ThemeManager.color(p.surface0());

        for (Map.Entry<String, NavItem> entry : navItems.entrySet()) {
            JButton btn = entry.getValue().button();
            boolean active = entry.getKey().equals(activeCard);
            Color fg = active ? activeFg : inactiveFg;
            btn.setBackground(active ? activeBg : inactiveBg);
            btn.setForeground(fg);
            btn.setIcon(entry.getValue().iconBuilder().apply(fg));
        }
    }
}
