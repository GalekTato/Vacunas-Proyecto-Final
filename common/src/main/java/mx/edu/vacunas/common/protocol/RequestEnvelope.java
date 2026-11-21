package mx.edu.vacunas.common.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Sobre de solicitud NDJSON enviado por un cliente al servidor.
 */
public record RequestEnvelope(
        String requestId,
        long sequence,
        OperationType operation,
        String clientLabel,
        JsonNode payload) {
}
