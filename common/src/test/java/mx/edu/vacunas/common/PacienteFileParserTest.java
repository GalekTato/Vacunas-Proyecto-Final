package mx.edu.vacunas.common;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.parser.FechaParser;
import mx.edu.vacunas.common.parser.PacienteFileParser;
import mx.edu.vacunas.common.parser.PacienteFileSerializer;
import mx.edu.vacunas.common.parser.ParseResult;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PacienteFileParserTest {

    private static Path resolveSeedFile() {
        Path fromResources = Path.of("src/test/resources/pacientes-seed.txt");
        if (Files.exists(fromResources)) {
            return fromResources;
        }
        Path fromRootResources = Path.of("common/src/test/resources/pacientes-seed.txt");
        if (Files.exists(fromRootResources)) {
            return fromRootResources;
        }
        throw new IllegalStateException("No se encontró pacientes-seed.txt desde " + Path.of("").toAbsolutePath());
    }

    @Test
    void parsesAll15RealPatientsIncludingEdgeCases() throws IOException {
        ParseResult result = PacienteFileParser.parseFile(resolveSeedFile());
        assertEquals(List.of(), result.warnings(), "No debe haber advertencias en el archivo semilla");
        assertEquals(15, result.pacientes().size(), "Deben cargarse exactamente 15 pacientes");

        Paciente emilia = result.pacientes().stream()
                .filter(p -> p.nombre().equals("Emilia Vargas Soto"))
                .findFirst()
                .orElseThrow();
        assertEquals(1, emilia.aplicadas().size());
        assertTrue(emilia.proximas().isEmpty());
        assertEquals(6, emilia.calcularEdad(FechaParser.parse("15/10/2026")));

        Paciente alma = result.pacientes().stream()
                .filter(p -> p.nombre().equals("Alma Sofia Torres"))
                .findFirst()
                .orElseThrow();
        assertTrue(alma.aplicadas().isEmpty());
        assertTrue(alma.proximas().isEmpty());

        Paciente gael = result.pacientes().stream()
                .filter(p -> p.nombre().equals("Gael, Razo, Montanez"))
                .findFirst()
                .orElseThrow();
        assertEquals(3, gael.aplicadas().size());
        assertEquals(1, gael.proximas().size());
    }

    @Test
    void supportsRoundTripSerializationAndBomStripping() {
        Paciente original = PacienteFileParser.parseLine(
                "\uFEFFNieves, Casco, Ramirez; 27/09/2020; hepatitis B, 25/05/2023; ;");
        assertEquals("Nieves, Casco, Ramirez", original.nombre());
        assertEquals(1, original.aplicadas().size());
        assertTrue(original.proximas().isEmpty());

        String serialized = PacienteFileSerializer.toLine(original);
        Paciente reparsed = PacienteFileParser.parseLine(serialized);
        assertEquals(original, reparsed);
    }

    @Test
    void rejectsMalformedLinesAndCollectsWarnings() {
        ParseResult res = PacienteFileParser.parseLines(List.of(
                "Paciente Valido; 10/10/2020; ; .",
                "Paciente Malo; 29/02/2023; ; .",
                "Otro Malo; 10/10/2020; vacunaSinFecha; ."
        ));
        assertEquals(1, res.pacientes().size());
        assertEquals(2, res.warnings().size());
    }
}
