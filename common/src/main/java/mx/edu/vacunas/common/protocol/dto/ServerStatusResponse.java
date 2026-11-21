package mx.edu.vacunas.common.protocol.dto;

public record ServerStatusResponse(
        String status,
        int totalPatients,
        int activeClients,
        int maxClients,
        int workerPoolSize,
        long totalRequests,
        long readRequests,
        long writeRequests,
        long uptimeSeconds,
        String dataFile) {
}
