package mx.edu.vacunas.server.metrics;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Contadores lock-free para observabilidad en tiempo real del servidor.
 */
public final class ServerMetrics {

    private final Instant startedAt = Instant.now();
    private final AtomicInteger activeClients = new AtomicInteger(0);
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong readRequests = new AtomicLong(0);
    private final AtomicLong writeRequests = new AtomicLong(0);
    private final AtomicLong clientIdSequence = new AtomicLong(0);

    public long nextClientId() {
        return clientIdSequence.incrementAndGet();
    }

    public int clientConnected() {
        return activeClients.incrementAndGet();
    }

    public int clientDisconnected() {
        return activeClients.decrementAndGet();
    }

    public void recordRead() {
        totalRequests.incrementAndGet();
        readRequests.incrementAndGet();
    }

    public void recordWrite() {
        totalRequests.incrementAndGet();
        writeRequests.incrementAndGet();
    }

    public int activeClients() {
        return activeClients.get();
    }

    public long totalRequests() {
        return totalRequests.get();
    }

    public long readRequests() {
        return readRequests.get();
    }

    public long writeRequests() {
        return writeRequests.get();
    }

    public long uptimeSeconds() {
        return Duration.between(startedAt, Instant.now()).toSeconds();
    }
}
