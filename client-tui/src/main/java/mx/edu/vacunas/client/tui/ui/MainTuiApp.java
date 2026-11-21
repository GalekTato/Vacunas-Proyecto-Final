package mx.edu.vacunas.client.tui.ui;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.screen.TerminalScreen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.Terminal;
import mx.edu.vacunas.client.core.ClientConfig;
import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.tui.theme.CatppuccinLanternaTheme;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.protocol.dto.ServerStatusResponse;
import mx.edu.vacunas.common.theme.CatppuccinPalette;
import mx.edu.vacunas.common.theme.ThemeMode;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Interfaz TUI moderna basada en Lanterna True-Color con menú clínico natural
 * y paleta Catppuccin Mocha/Latte (Sapphire y Peach).
 */
public final class MainTuiApp {

    private final ClientConfig initialConfig;
    private final VacunasClientService service;

    private ThemeMode themeMode;
    private String host;
    private int port;
    private LocalDate workDate;

    private MultiWindowTextGUI gui;
    private EmptySpace backdrop;
    private Label titleLabel;
    private Label connectionLabel;
    private Label configLabel;
    private Label telemetryLabel;

    public MainTuiApp(ClientConfig config, VacunasClientService service) {
        this.initialConfig = config;
        this.service = service;
        this.themeMode = config.theme();
        this.host = config.host();
        this.port = config.port();
        this.workDate = config.workDate();
    }

    public void run() throws IOException {
        try {
            service.connect(host, port);
        } catch (ClientException ignored) {
            // Permite abrir la TUI e iniciar/reconfigurar la conexión manualmente
        }

        try (Terminal terminal = createAdaptiveTerminal();
             Screen screen = new TerminalScreen(terminal)) {
            screen.startScreen();

            this.backdrop = new EmptySpace(CatppuccinLanternaTheme.rgb(CatppuccinPalette.forMode(themeMode).mantle()));
            this.gui = new MultiWindowTextGUI(screen, new DefaultWindowManager(), backdrop);
            gui.setTheme(CatppuccinLanternaTheme.buildLanternaTheme(themeMode));

            BasicWindow mainWindow = buildMainWindow();
            refreshHeaderAndColors();
            if (service.isConnected()) {
                try {
                    ServiceResult<ServerStatusResponse> ping = service.ping();
                    telemetryLabel.setText(TuiSupport.formatTelemetry(ping.meta(), ping.sequence()));
                } catch (ClientException ignored) {
                    refreshHeaderAndColors();
                }
            }

            gui.addWindowAndWait(mainWindow);
            screen.stopScreen();
        }
    }

    private BasicWindow buildMainWindow() {
        BasicWindow window = new BasicWindow("Clínica de Vacunas Pediátricas - Terminal");
        window.setHints(List.of(Window.Hint.CENTERED));

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.setPreferredSize(new TerminalSize(84, 22));

        titleLabel = new Label("CLINICA DE VACUNAS PEDIATRICAS (SERVIDOR TCP MULTIHILO)").addStyle(SGR.BOLD);
        connectionLabel = new Label("");
        configLabel = new Label("");
        telemetryLabel = new Label("Listo. Elija una sección [1-7], F2 (Tema) o Q (Salir).");

        Panel headerBox = new Panel(new LinearLayout(Direction.VERTICAL));
        headerBox.addComponent(titleLabel);
        headerBox.addComponent(connectionLabel);
        headerBox.addComponent(configLabel);

        Panel menuPanel = new Panel(new LinearLayout(Direction.VERTICAL));
        menuPanel.addComponent(new Button("1. Directorio de Pacientes (Nombres, Completo 5 en 5, Detalle)",
                () -> executeGuarded(() -> DirectoryDialogs.showMenu(gui, service, workDate, this::toggleTheme, this::updateTelemetry))));
        menuPanel.addComponent(new Button("2. Gestión de Pacientes (Registrar, Modificar, Eliminar)",
                () -> executeGuarded(() -> PatientManagementDialogs.showMenu(gui, service, this::toggleTheme, this::updateTelemetry))));
        menuPanel.addComponent(new Button("3. Gestión de Vacunas (Aplicada, Próxima, Editar/Eliminar)",
                () -> executeGuarded(() -> VaccineManagementDialogs.showMenu(gui, service, workDate, this::toggleTheme, this::updateTelemetry))));
        menuPanel.addComponent(new Button("4. Consultas y Agenda (Mes actual, Próximos 7 días, Edades)",
                () -> executeGuarded(() -> QueriesAgendaDialogs.showMenu(gui, service, workDate, this::toggleTheme, this::updateTelemetry))));
        menuPanel.addComponent(new Button("5. Estadísticas (Aplicadas última semana, Próxima siguiente mes)",
                () -> executeGuarded(() -> StatisticsDialogs.showMenu(gui, service, workDate, this::toggleTheme, this::updateTelemetry))));
        menuPanel.addComponent(new Button("6. Salud del Servidor Central", this::runPing));
        menuPanel.addComponent(new Button("7. Configurar Conexión (Host/Puerto) y Fecha de Trabajo", this::showSettingsDialog));

        Panel actionBar = TuiSupport.spacedHorizontalButtons(
                new Button("Tema [F2]", this::toggleTheme),
                new Button("Reconectar", this::reconnect),
                new Button("Salir [Q]", window::close));

        root.addComponent(headerBox.withBorder(Borders.singleLine("Estado y Sesión")));
        root.addComponent(menuPanel.withBorder(Borders.singleLine("Secciones Clínicas")));
        root.addComponent(actionBar);
        root.addComponent(telemetryLabel.withBorder(Borders.singleLine("Telemetría de Concurrencia")));

        window.setComponent(root);
        window.addWindowListener(new WindowListenerAdapter() {
            @Override
            public void onUnhandledInput(Window basePane, KeyStroke keyStroke, AtomicBoolean hasBeenHandled) {
                if (keyStroke.getKeyType() == KeyType.F2) {
                    toggleTheme();
                    hasBeenHandled.set(true);
                } else if (keyStroke.getKeyType() == KeyType.Character) {
                    char ch = Character.toLowerCase(keyStroke.getCharacter());
                    switch (ch) {
                        case '1' -> executeGuarded(() -> DirectoryDialogs.showMenu(gui, service, workDate, MainTuiApp.this::toggleTheme, MainTuiApp.this::updateTelemetry));
                        case '2' -> executeGuarded(() -> PatientManagementDialogs.showMenu(gui, service, MainTuiApp.this::toggleTheme, MainTuiApp.this::updateTelemetry));
                        case '3' -> executeGuarded(() -> VaccineManagementDialogs.showMenu(gui, service, workDate, MainTuiApp.this::toggleTheme, MainTuiApp.this::updateTelemetry));
                        case '4' -> executeGuarded(() -> QueriesAgendaDialogs.showMenu(gui, service, workDate, MainTuiApp.this::toggleTheme, MainTuiApp.this::updateTelemetry));
                        case '5' -> executeGuarded(() -> StatisticsDialogs.showMenu(gui, service, workDate, MainTuiApp.this::toggleTheme, MainTuiApp.this::updateTelemetry));
                        case '6' -> runPing();
                        case '7' -> showSettingsDialog();
                        case 'q' -> window.close();
                        default -> {
                            return;
                        }
                    }
                    hasBeenHandled.set(true);
                }
            }
        });
        return window;
    }

    private void executeGuarded(Runnable action) {
        if (!service.isConnected()) {
            reconnect();
            if (!service.isConnected()) {
                return;
            }
        }
        action.run();
        refreshHeaderAndColors();
    }

    private void runPing() {
        executeGuarded(() -> {
            try {
                ServiceResult<ServerStatusResponse> res = service.ping();
                updateTelemetry(res);
                ServerStatusResponse s = res.data();
                long ms = res.meta() != null ? res.meta().durationMs() : 0L;
                TuiSupport.showInfo(gui, "Salud del Servidor Central",
                        "Estado: " + s.status() + " (" + ms + " ms)"
                                + "\nPacientes en memoria: " + s.totalPatients()
                                + "\nClientes conectados: " + s.activeClients() + " / " + s.maxClients()
                                + "\nPool trabajadores internos: " + s.workerPoolSize() + " hilos"
                                + "\nOperaciones reales: " + s.totalRequests()
                                + " (Lecturas: " + s.readRequests() + ", Escrituras: " + s.writeRequests() + ")"
                                + "\nUptime: " + s.uptimeSeconds() + "s"
                                + "\nArchivo central: " + s.dataFile());
            } catch (ClientException ex) {
                TuiSupport.showError(gui, "Error en Salud", ex.getMessage());
            }
        });
    }

    private void reconnect() {
        try {
            service.connect(host, port);
            ServiceResult<ServerStatusResponse> res = service.ping();
            updateTelemetry(res);
        } catch (ClientException ex) {
            TuiSupport.showError(gui, "Conexión fallida", ex.getMessage());
        }
        refreshHeaderAndColors();
    }

    private void showSettingsDialog() {
        BasicWindow dialog = new BasicWindow("Configuración de Cliente");
        dialog.setHints(List.of(Window.Hint.CENTERED));

        Panel form = new Panel(new GridLayout(2));
        TextBox hostBox = new TextBox(new TerminalSize(24, 1), host);
        TextBox portBox = new TextBox(new TerminalSize(10, 1), String.valueOf(port));
        TextBox dateBox = new TextBox(new TerminalSize(14, 1), FechaParser.format(workDate));

        form.addComponent(new Label("Host del servidor:"));
        form.addComponent(hostBox);
        form.addComponent(new Label("Puerto TCP:"));
        form.addComponent(portBox);
        form.addComponent(new Label("Fecha de trabajo (DD/MM/AAAA):"));
        form.addComponent(dateBox);

        Button applyBtn = new Button("Aplicar y Conectar", () -> {
            try {
                String newHost = hostBox.getText().trim();
                int newPort = Integer.parseInt(portBox.getText().trim());
                if (newPort < 1 || newPort > 65535) {
                    throw new IllegalArgumentException("Puerto fuera de rango (1..65535)");
                }
                LocalDate newDate = FechaParser.parse(dateBox.getText());
                this.host = newHost;
                this.port = newPort;
                this.workDate = newDate;
                service.connect(host, port);
                ServiceResult<ServerStatusResponse> ping = service.ping();
                updateTelemetry(ping);
                refreshHeaderAndColors();
                dialog.close();
            } catch (Exception ex) {
                TuiSupport.showError(gui, "Configuración inválida", ex.getMessage());
            }
        });

        Panel root = new Panel(new LinearLayout(Direction.VERTICAL));
        root.addComponent(form);
        root.addComponent(new EmptySpace(new TerminalSize(1, 1)));
        root.addComponent(TuiSupport.spacedHorizontalButtons(applyBtn, new Button("Cancelar [Esc]", dialog::close)));

        dialog.setComponent(root);
        TuiSupport.attachGlobalHotkeys(dialog, this::toggleTheme, dialog::close);
        gui.addWindowAndWait(dialog);
    }

    private void toggleTheme() {
        themeMode = themeMode.toggle();
        gui.setTheme(CatppuccinLanternaTheme.buildLanternaTheme(themeMode));
        refreshHeaderAndColors();
        try {
            gui.getScreen().doResizeIfNecessary();
            gui.updateScreen();
        } catch (IOException ignored) {
        }
    }

    private void updateTelemetry(ServiceResult<?> result) {
        telemetryLabel.setText(TuiSupport.formatTelemetry(result.meta(), result.sequence()));
    }

    private void refreshHeaderAndColors() {
        CatppuccinPalette p = CatppuccinPalette.forMode(themeMode);
        backdrop.setColor(CatppuccinLanternaTheme.rgb(p.mantle()));

        titleLabel.setForegroundColor(CatppuccinLanternaTheme.rgb(p.sapphire()));
        boolean connected = service.isConnected();
        connectionLabel.setForegroundColor(CatppuccinLanternaTheme.rgb(connected ? p.green() : p.red()));
        connectionLabel.setText(String.format(
                "Estado: %s (%s:%d) | Cliente: %s",
                connected ? "[CONECTADO]" : "[DESCONECTADO]",
                host,
                port,
                initialConfig.clientName()));
        configLabel.setForegroundColor(CatppuccinLanternaTheme.rgb(p.subtext0()));
        configLabel.setText(String.format(
                "Fecha de trabajo: %s | Tema activo: %s [F2 para alternar]",
                FechaParser.format(workDate),
                themeMode.displayName()));
        telemetryLabel.setForegroundColor(CatppuccinLanternaTheme.rgb(p.peach()));
    }

    private static Terminal createAdaptiveTerminal() throws IOException {
        try {
            return new DefaultTerminalFactory()
                    .setForceTextTerminal(true)
                    .createTerminal();
        } catch (IOException ex) {
            return new DefaultTerminalFactory().createTerminal();
        }
    }
}
