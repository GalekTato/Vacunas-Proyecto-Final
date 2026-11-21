package mx.edu.vacunas.client.core;

import mx.edu.vacunas.common.theme.ThemeMode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ClientConfigTest {

    @Test
    void parsesCliOptionsProperly() {
        ClientConfig cfg = ClientConfig.parse(new String[]{
                "--tui", "--host", "192.168.1.50", "--port", "6060",
                "--theme", "latte", "--name", "Maq2", "--work-date", "15/10/2026"
        }, ClientConfig.UiMode.GUI);

        assertEquals(ClientConfig.UiMode.TUI, cfg.uiMode());
        assertEquals("192.168.1.50", cfg.host());
        assertEquals(6060, cfg.port());
        assertEquals(ThemeMode.LATTE, cfg.theme());
        assertEquals("Maq2", cfg.clientName());
        assertEquals(LocalDate.of(2026, 10, 15), cfg.workDate());
    }

    @Test
    void rejectsInvalidPortOrTheme() {
        assertThrows(IllegalArgumentException.class,
                () -> ClientConfig.parse(new String[]{"--port", "70000"}, ClientConfig.UiMode.GUI));
        assertThrows(IllegalArgumentException.class,
                () -> ClientConfig.parse(new String[]{"--theme", "frappe"}, ClientConfig.UiMode.TUI));
        assertThrows(IllegalArgumentException.class,
                () -> ClientConfig.parse(new String[]{"--work-date", "29/02/2023"}, ClientConfig.UiMode.TUI));
    }
}
