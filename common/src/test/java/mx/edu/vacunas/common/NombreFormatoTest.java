package mx.edu.vacunas.common;

import mx.edu.vacunas.common.parser.NombreFormato;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NombreFormatoTest {

    @Test
    void convertsBetweenStorageAndDisplayFormatsWithoutExposingCommas() {
        assertEquals("Gael Razo Montanez", NombreFormato.toDisplayName("Gael, Razo, Montanez"));
        assertEquals("Maria de Jesus De la Torre Cazares",
                NombreFormato.toDisplayName("Maria de Jesus, De la Torre, Cazares"));
        assertEquals("Alma Sofia Torres", NombreFormato.toDisplayName("Alma Sofia Torres"));

        assertEquals("Gael, Razo, Montanez",
                NombreFormato.toStorageName("Gael", "Razo", "Montanez"));
        assertEquals("Juan de Dios, Hernandez",
                NombreFormato.toStorageName("Juan de Dios", "Hernandez", ""));

        NombreFormato.NameParts commaParts = NombreFormato.splitForForm("Gael, Razo, Montanez");
        assertEquals(new NombreFormato.NameParts("Gael", "Razo", "Montanez"), commaParts);

        NombreFormato.NameParts plainParts = NombreFormato.splitForForm("Alma Sofia Torres");
        assertEquals(new NombreFormato.NameParts("Alma", "Sofia", "Torres"), plainParts);
    }

    @Test
    void normalizesAccentsCommasAndTokenOrderInMatches() {
        assertEquals("gael razo montanez", NombreFormato.normalizeForSearch("Gael, Razo, Montañez"));
        assertTrue(NombreFormato.matchesTokens("Gael, Razo, Montanez", "gael montañez"));
        assertTrue(NombreFormato.matchesTokens("Gael, Razo, Montanez", "razo gael"));
        assertFalse(NombreFormato.matchesTokens("Gael, Razo, Montanez", "gael lopez"));

        assertEquals(0, NombreFormato.rankMatch("Gael Razo Montanez", "gael ra"));
        assertEquals(1, NombreFormato.rankMatch("Gael Razo Montanez", "razo"));
        assertEquals(2, NombreFormato.rankMatch("Gael Razo Montanez", "ae"));
        assertEquals(-1, NombreFormato.rankMatch("Gael Razo Montanez", "xyz"));
    }
}
