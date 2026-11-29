package mx.edu.vacunas.common.parser;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Utilidades para desacoplar el formato de almacenamiento con comas en pacientes.txt / SQLite
 * del formato natural sin comas mostrado al usuario en GUI y TUI, y normalizar búsquedas.
 */
public final class NombreFormato {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    public record NameParts(String nombres, String primerApellido, String segundoApellido) {
    }

    private NombreFormato() {
    }

    /**
     * Convierte un nombre de almacén (ej. "Gael, Razo, Montanez") a texto limpio visible
     * ("Gael Razo Montanez").
     */
    public static String toDisplayName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "";
        }
        return MULTI_SPACE.matcher(rawName.replace(',', ' ').trim()).replaceAll(" ");
    }

    /**
     * Construye el nombre en formato de almacén ("Nombres, PrimerApellido[, SegundoApellido]")
     * a partir de los campos naturales del formulario.
     */
    public static String toStorageName(String nombres, String primerApellido, String segundoApellido) {
        String cleanNombres = cleanSegment(nombres);
        String cleanPaterno = cleanSegment(primerApellido);
        String cleanMaterno = cleanSegment(segundoApellido);

        if (cleanNombres.isEmpty()) {
            throw new IllegalArgumentException("El nombre del paciente es obligatorio");
        }
        if (cleanPaterno.isEmpty()) {
            throw new IllegalArgumentException("El primer apellido del paciente es obligatorio");
        }
        if (cleanMaterno.isEmpty()) {
            return cleanNombres + ", " + cleanPaterno;
        }
        return cleanNombres + ", " + cleanPaterno + ", " + cleanMaterno;
    }

    /**
     * Separa un nombre de almacén o visible en sus componentes para editar en formulario.
     */
    public static NameParts splitForForm(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return new NameParts("", "", "");
        }
        if (rawName.indexOf(',') >= 0) {
            String[] parts = rawName.split(",", -1);
            String nombres = cleanSegment(parts[0]);
            String paterno = parts.length >= 2 ? cleanSegment(parts[1]) : "";
            StringBuilder materno = new StringBuilder();
            for (int i = 2; i < parts.length; i++) {
                String seg = cleanSegment(parts[i]);
                if (!seg.isEmpty()) {
                    if (!materno.isEmpty()) {
                        materno.append(' ');
                    }
                    materno.append(seg);
                }
            }
            return new NameParts(nombres, paterno, materno.toString());
        }

        String display = toDisplayName(rawName);
        String[] words = display.split(" ");
        if (words.length == 1) {
            return new NameParts(words[0], "", "");
        }
        if (words.length == 2) {
            return new NameParts(words[0], words[1], "");
        }
        StringBuilder nombres = new StringBuilder();
        for (int i = 0; i < words.length - 2; i++) {
            if (!nombres.isEmpty()) {
                nombres.append(' ');
            }
            nombres.append(words[i]);
        }
        return new NameParts(nombres.toString(), words[words.length - 2], words[words.length - 1]);
    }

    /**
     * Normaliza un texto para comparación/ordenamiento eliminando comas, acentos, diacríticos,
     * mayúsculas y espacios repetidos.
     */
    public static String normalizeForSearch(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String withoutCommas = text.replace(',', ' ').trim();
        String collapsed = MULTI_SPACE.matcher(withoutCommas).replaceAll(" ");
        String decomposed = Normalizer.normalize(collapsed, Normalizer.Form.NFD);
        return DIACRITICS.matcher(decomposed).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /**
     * Verifica si todas las palabras normalizadas de la búsqueda aparecen en el candidato,
     * sin importar comas, acentos ni el orden entre nombre y apellidos.
     */
    public static boolean matchesTokens(String candidate, String query) {
        String normQuery = normalizeForSearch(query);
        if (normQuery.isEmpty()) {
            return false;
        }
        String normCandidate = normalizeForSearch(candidate);
        if (normCandidate.isEmpty()) {
            return false;
        }
        for (String token : normQuery.split(" ")) {
            if (!normCandidate.contains(token)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Clasifica qué tan buena es una coincidencia para ordenar sugerencias de autocompletado:
     * 0 = prefijo directo, 1 = palabra inicia con el primer token, 2 = coincidencia general, -1 = no coincide.
     */
    public static int rankMatch(String candidate, String query) {
        String normQuery = normalizeForSearch(query);
        if (normQuery.isEmpty()) {
            return 0;
        }
        String normCandidate = normalizeForSearch(candidate);
        if (normCandidate.isEmpty()) {
            return -1;
        }
        String[] tokens = normQuery.split(" ");
        for (String token : tokens) {
            if (!normCandidate.contains(token)) {
                return -1;
            }
        }
        if (normCandidate.startsWith(normQuery)) {
            return 0;
        }
        String firstToken = tokens[0];
        for (String word : normCandidate.split(" ")) {
            if (word.startsWith(firstToken)) {
                return 1;
            }
        }
        return 2;
    }

    private static String cleanSegment(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.indexOf(';') >= 0 || trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("El nombre del paciente no puede contener ';' ni saltos de línea");
        }
        return MULTI_SPACE.matcher(trimmed.replace(',', ' ').trim()).replaceAll(" ");
    }
}
