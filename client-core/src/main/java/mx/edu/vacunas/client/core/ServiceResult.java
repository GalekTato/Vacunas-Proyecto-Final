package mx.edu.vacunas.client.core;

import mx.edu.vacunas.common.protocol.ExecutionMetadata;

/**
 * Resultado tipado junto con los metadatos de hilos y secuencia retornados por el servidor.
 */
public record ServiceResult<T>(
        T data,
        ExecutionMetadata meta,
        long sequence,
        String requestId) {
}
