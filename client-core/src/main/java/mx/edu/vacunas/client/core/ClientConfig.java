package mx.edu.vacunas.client.core;

import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.theme.ThemeMode;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Configuración CLI compartida para clientes TUI y GUI.
 */
public record ClientConfig(
        UiMode uiMode,
        String host,
        int port,
        ThemeMode theme,
        String clientName,
        LocalDate workDate) {

    public enum UiMode {
        TUI,
        GUI
    }

    public ClientConfig {
        Objects.requireNonNull(uiMode);
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("El host no puede estar vacío");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Puerto fuera de rango (1..65535): " + port);
        }
        Objects.requireNonNull(theme);
        if (clientName == null || clientName.isBlank()) {
            clientName = "Cliente-" + uiMode.name();
        }
        Objects.requireNonNull(workDate);
        host = host.trim();
        clientName = clientName.trim();
    }

    public static ClientConfig parse(String[] args, UiMode defaultMode) {
        UiMode uiMode = defaultMode;
        String host = "127.0.0.1";
        int port = 5050;
        ThemeMode theme = ThemeMode.MOCHA;
        String name = null;
        LocalDate workDate = LocalDate.now();

        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--tui" -> uiMode = UiMode.TUI;
                    case "--gui" -> uiMode = UiMode.GUI;
                    case "--host" -> host = nextVal(args, ++i, "--host");
                    case "--port" -> port = parsePort(nextVal(args, ++i, "--port"));
                    case "--theme" -> theme = ThemeMode.fromArg(nextVal(args, ++i, "--theme"));
                    case "--name" -> name = nextVal(args, ++i, "--name");
                    case "--work-date" -> workDate = FechaParser.parse(nextVal(args, ++i, "--work-date"));
                    default -> throw new IllegalArgumentException("Argumento desconocido: " + arg);
                }
            }
        }
        if (name == null) {
            name = "Cliente-" + uiMode.name();
        }
        return new ClientConfig(uiMode, host, port, theme, name, workDate);
    }

    private static String nextVal(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Falta el valor para " + flag);
        }
        return args[index];
    }

    private static int parsePort(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Puerto inválido: " + raw, ex);
        }
    }
}
