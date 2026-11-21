package mx.edu.vacunas.common.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import mx.edu.vacunas.common.parser.FechaParser;

import java.time.LocalDate;

/**
 * Códec NDJSON (una línea JSON por mensaje) compartido entre servidor y clientes.
 */
public final class ProtocolCodec {

    private static final ObjectMapper MAPPER = createMapper();

    private ProtocolCodec() {
    }

    private static ObjectMapper createMapper() {
        JavaTimeModule timeModule = new JavaTimeModule();
        timeModule.addSerializer(LocalDate.class, new LocalDateSerializer(FechaParser.FORMATTER));
        timeModule.addDeserializer(LocalDate.class, new LocalDateDeserializer(FechaParser.FORMATTER));

        return JsonMapper.builder()
                .addModule(timeModule)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(SerializationFeature.INDENT_OUTPUT)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String encode(Object value) {
        try {
            String json = MAPPER.writeValueAsString(value);
            if (json.indexOf('\n') >= 0 || json.indexOf('\r') >= 0) {
                throw new IllegalStateException("El mensaje NDJSON contiene saltos de línea no escapados");
            }
            return json;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("No se pudo serializar el mensaje NDJSON", ex);
        }
    }

    public static <T> T decode(String jsonLine, Class<T> type) {
        if (jsonLine == null || jsonLine.isBlank()) {
            throw new IllegalArgumentException("Mensaje NDJSON vacío");
        }
        try {
            return MAPPER.readValue(jsonLine, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Mensaje NDJSON inválido: " + ex.getMessage(), ex);
        }
    }

    public static JsonNode toJsonNode(Object value) {
        if (value == null) {
            return MAPPER.createObjectNode();
        }
        return MAPPER.valueToTree(value);
    }

    public static <T> T fromJsonNode(JsonNode node, Class<T> type) {
        if (node == null || node.isNull()) {
            try {
                return MAPPER.treeToValue(MAPPER.createObjectNode(), type);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("No se pudo construir payload por defecto para " + type.getSimpleName(), ex);
            }
        }
        try {
            return MAPPER.treeToValue(node, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Payload inválido para " + type.getSimpleName() + ": " + ex.getMessage(), ex);
        }
    }
}
