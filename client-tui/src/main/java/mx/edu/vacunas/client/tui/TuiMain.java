package mx.edu.vacunas.client.tui;

import mx.edu.vacunas.client.core.ClientConfig;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.tui.ui.MainTuiApp;

/**
 * Punto de entrada CLI del cliente en modo TUI (Lanterna + Catppuccin).
 */
public final class TuiMain {

    private TuiMain() {
    }

    public static void main(String[] args) throws Exception {
        ClientConfig config = ClientConfig.parse(args, ClientConfig.UiMode.TUI);
        try (VacunasClientService service = new VacunasClientService(config.clientName())) {
            new MainTuiApp(config, service).run();
        }
    }
}
