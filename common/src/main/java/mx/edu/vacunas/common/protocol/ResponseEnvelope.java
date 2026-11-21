package mx.edu.vacunas.common.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Sobre de respuesta NDJSON devuelto por el servidor al cliente solicitante.
 */
public record ResponseEnvelope(
        String requestId,
        long sequence,
        OperationType operation,
        String status,
        String errorCode,
        String errorMessage,
        ExecutionMetadata meta,
        JsonNode data) {

    public static final String STATUS_OK = "OK";
    public static final String STATUS_ERROR = "ERROR";

    public static ResponseEnvelope ok(
            String requestId,
            long sequence,
            OperationType operation,
            ExecutionMetadata meta,
            JsonNode data) {
        return new ResponseEnvelope(requestId, sequence, operation, STATUS_OK, null, null, meta, data);
    }

    public static ResponseEnvelope error(
            String requestId,
            long sequence,
            OperationType operation,
            String errorCode,
            String errorMessage,
            ExecutionMetadata meta) {
        return new ResponseEnvelope(requestId, sequence, operation, STATUS_ERROR, errorCode, errorMessage, meta, null);
    }

    public boolean isOk() {
        return STATUS_OK.equalsIgnoreCase(status);
    }
}
