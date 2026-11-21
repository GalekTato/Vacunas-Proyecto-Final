package mx.edu.vacunas.client.gui;

import mx.edu.vacunas.client.core.ClientConfig;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.client.gui.theme.ThemeManager;
import mx.edu.vacunas.client.gui.ui.DashboardFrame;

import javax.swing.*;

/**
 * Punto de entrada CLI del cliente en modo GUI (Swing + FlatLaf + Catppuccin).
 */
public final class GuiMain {

    private GuiMain() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        ClientConfig config = ClientConfig.parse(args, ClientConfig.UiMode.GUI);
        VacunasClientService service = new VacunasClientService(config.clientName());

        SwingUtilities.invokeLater(() -> {
            ThemeManager.applyInitial(config.theme());
            DashboardFrame frame = new DashboardFrame(config, service);
            frame.setVisible(true);
        });
    }
}
