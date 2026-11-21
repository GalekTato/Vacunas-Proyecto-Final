package mx.edu.vacunas.server;

import mx.edu.vacunas.common.protocol.ExecutionMetadata;
import mx.edu.vacunas.common.protocol.ProtocolCodec;
import mx.edu.vacunas.common.protocol.ResponseEnvelope;
import mx.edu.vacunas.server.metrics.ServerMetrics;
import mx.edu.vacunas.server.repository.PacienteRepository;
import mx.edu.vacunas.server.service.OperationDispatcher;
import mx.edu.vacunas.server.service.ParallelOperationEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Servidor TCP centralizado con hilo dedicado por cliente, control de admisión por Semaphore,
 * cierre limpio de sockets activos y pool interno paralelo.
 */
public final class VacunasServer implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(VacunasServer.class);
    private static final int CLIENT_IDLE_TIMEOUT_MS = 600_000; // 10 minutos
    private static final int PERMIT_WAIT_MS = 200;

    private final String bindHost;
    private final int requestedPort;
    private final int maxClients;
    private final Semaphore connectionSemaphore;
    private final ServerMetrics metrics = new ServerMetrics();
    private final ParallelOperationEngine engine;
    private final OperationDispatcher dispatcher;
    private final Set<Socket> activeSockets = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ServerSocket serverSocket;
    private Thread acceptorThread;

    public VacunasServer(
            String bindHost,
            int requestedPort,
            PacienteRepository repository,
            int workerThreads,
            int maxClients,
            int targetPartitions) {
        this.bindHost = Objects.requireNonNull(bindHost);
        this.requestedPort = requestedPort;
        this.maxClients = Math.max(1, maxClients);
        this.connectionSemaphore = new Semaphore(this.maxClients, true);
        this.engine = new ParallelOperationEngine(repository, workerThreads, targetPartitions);
        this.dispatcher = new OperationDispatcher(engine, metrics, this.maxClients);
    }

    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(InetAddress.getByName(bindHost), requestedPort), 128);
        this.serverSocket = ss;

        LOG.info("Servidor Central Vacunas iniciado en {}:{} | workers={} | maxClients={}",
                bindHost, ss.getLocalPort(), engine.workerPoolSize(), maxClients);

        this.acceptorThread = Thread.ofPlatform()
                .name("vacunas-acceptor")
                .start(this::acceptLoop);
    }

    public int port() {
        ServerSocket ss = serverSocket;
        return ss != null ? ss.getLocalPort() : requestedPort;
    }

    public boolean isRunning() {
        return running.get();
    }

    private void acceptLoop() {
        while (running.get()) {
            Socket clientSocket = null;
            boolean permitAcquired = false;
            try {
                clientSocket = serverSocket.accept();
                clientSocket.setTcpNoDelay(true);
                clientSocket.setKeepAlive(true);
                clientSocket.setSoTimeout(CLIENT_IDLE_TIMEOUT_MS);

                permitAcquired = connectionSemaphore.tryAcquire(PERMIT_WAIT_MS, TimeUnit.MILLISECONDS);
                if (!permitAcquired) {
                    rejectBusyClient(clientSocket);
                    continue;
                }

                long clientId = metrics.nextClientId();
                metrics.clientConnected();
                activeSockets.add(clientSocket);
                ClientHandler handler = new ClientHandler(
                        clientSocket,
                        clientId,
                        dispatcher,
                        connectionSemaphore,
                        metrics,
                        activeSockets);
                try {
                    Thread.ofPlatform()
                            .name("client-handler-" + clientId)
                            .start(handler);
                } catch (Throwable startError) {
                    activeSockets.remove(clientSocket);
                    metrics.clientDisconnected();
                    connectionSemaphore.release();
                    permitAcquired = false;
                    closeQuietly(clientSocket);
                    LOG.error("No se pudo iniciar hilo para cliente #{}: {}", clientId, startError.getMessage());
                }
            } catch (InterruptedException ex) {
                if (permitAcquired) {
                    connectionSemaphore.release();
                }
                closeQuietly(clientSocket);
                Thread.currentThread().interrupt();
                break;
            } catch (SocketException ex) {
                if (permitAcquired) {
                    connectionSemaphore.release();
                }
                closeQuietly(clientSocket);
                if (running.get()) {
                    LOG.warn("Error de socket en ciclo accept(): {}", ex.getMessage());
                }
                break;
            } catch (IOException ex) {
                if (permitAcquired) {
                    connectionSemaphore.release();
                }
                closeQuietly(clientSocket);
                if (running.get()) {
                    LOG.warn("Error aceptando conexión de cliente: {}", ex.getMessage());
                }
            }
        }
    }

    private void rejectBusyClient(Socket clientSocket) {
        try (Socket s = clientSocket;
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
            ExecutionMetadata meta = new ExecutionMetadata(
                    Thread.currentThread().getName(),
                    List.of(),
                    "NONE",
                    0,
                    0L,
                    OffsetDateTime.now().toString());
            ResponseEnvelope busy = ResponseEnvelope.error(
                    "server-busy",
                    -1L,
                    null,
                    "SERVER_BUSY",
                    "Servidor al límite de clientes simultáneos (" + maxClients + ")",
                    meta);
            writer.write(ProtocolCodec.encode(busy));
            writer.write('\n');
            writer.flush();
        } catch (IOException ignored) {
        }
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        closeQuietly(serverSocket);
        for (Socket active : activeSockets) {
            closeQuietly(active);
        }
        activeSockets.clear();
        if (acceptorThread != null) {
            acceptorThread.interrupt();
            try {
                acceptorThread.join(2000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        engine.close();
        LOG.info("Servidor Central Vacunas detenido correctamente.");
    }

    @Override
    public void close() {
        stop();
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Exception ignored) {
            }
        }
    }
}
