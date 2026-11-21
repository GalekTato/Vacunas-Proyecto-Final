package mx.edu.vacunas.common;

import mx.edu.vacunas.common.parser.FechaParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class FechaParserTest {

    @Test
    void acceptsValidDatesAndLeapYears() {
        LocalDate leap2024 = FechaParser.parse("29/02/2024");
        assertEquals(LocalDate.of(2024, 2, 29), leap2024);
        assertEquals("29/02/2024", FechaParser.format(leap2024));

        LocalDate leap2000 = FechaParser.parse("29/02/2000");
        assertEquals(LocalDate.of(2000, 2, 29), leap2000);
        assertTrue(FechaParser.isValid(" 08/01/2021 "));
    }

    @Test
    void rejectsInvalidCalendarDates() {
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse("29/02/2023"));
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse("29/02/1900"));
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse("31/04/2026"));
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse("32/01/2026"));
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse("2026-10-15"));
        assertThrows(IllegalArgumentException.class, () -> FechaParser.parse(""));
        assertFalse(FechaParser.isValid("30/02/2024"));
    }
}
