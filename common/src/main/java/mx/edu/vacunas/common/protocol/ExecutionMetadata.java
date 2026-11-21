package mx.edu.vacunas.common.protocol;

import java.util.List;

/**
 * Metadatos de ejecución concurrente devueltos en cada respuesta del servidor.
 */
public record ExecutionMetadata(
        String clientHandlerThread,
        List<String> workerThreads,
        String lockMode,
        int partitions,
        long durationMs,
        String serverTimestamp) {

    public ExecutionMetadata {
        workerThreads = workerThreads == null ? List.of() : List.copyOf(workerThreads);
    }
}
