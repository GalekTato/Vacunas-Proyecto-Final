package mx.edu.vacunas.server;

import mx.edu.vacunas.common.protocol.ExecutionMetadata;
import mx.edu.vacunas.common.protocol.ProtocolCodec;
import mx.edu.vacunas.common.protocol.RequestEnvelope;
import mx.edu.vacunas.common.protocol.ResponseEnvelope;
import mx.edu.vacunas.server.metrics.ServerMetrics;
import mx.edu.vacunas.server.service.OperationDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Semaphore;

/**
 * Hilo dedicado exclusivo por cada cliente conectado vía TCP.
 * Protege la escritura hacia el socket con un monitor dedicado para evitar entrelazado de bytes.
 */
public final class ClientHandler implements Runnable {

    private static final Logger LOG = LoggerFactory.getLogger(ClientHandler.class);
    private static final int MAX_LINE_CHARS = 1_048_576;

    private final Socket socket;
    private final long clientId;
    private final OperationDispatcher dispatcher;
    private final Semaphore connectionSemaphore;
    private final ServerMetrics metrics;
    private final Set<Socket> activeSockets;
    private final Object socketWriteLock = new Object();

    public ClientHandler(
            Socket socket,
            long clientId,
            OperationDispatcher dispatcher,
            Semaphore connectionSemaphore,
            ServerMetrics metrics,
            Set<Socket> activeSockets) {
        this.socket = Objects.requireNonNull(socket);
        this.clientId = clientId;
        this.dispatcher = Objects.requireNonNull(dispatcher);
        this.connectionSemaphore = Objects.requireNonNull(connectionSemaphore);
        this.metrics = Objects.requireNonNull(metrics);
        this.activeSockets = Objects.requireNonNull(activeSockets);
    }

    @Override
    public void run() {
        String remoteAddress = socket.getRemoteSocketAddress() != null
                ? socket.getRemoteSocketAddress().toString()
                : "desconocido";
        LOG.info("Cliente #{} conectado desde {} en hilo {}", clientId, remoteAddress, Thread.currentThread().getName());

        try (Socket managedSocket = socket;
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(managedSocket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(managedSocket.getOutputStream(), StandardCharsets.UTF_8))) {

            String line;
            while ((line = readBoundedLine(reader)) != null) {
                if (line.isBlank()) {
                    continue;
                }
                ResponseEnvelope response = handleLine(line);
                sendResponse(writer, response);
            }
        } catch (SocketTimeoutException ex) {
            LOG.info("Cliente #{} ({}) desconectado por inactividad", clientId, remoteAddress);
        } catch (IOException ex) {
            LOG.debug("Conexión cerrada con cliente #{} ({}): {}", clientId, remoteAddress, ex.getMessage());
        } finally {
            activeSockets.remove(socket);
            metrics.clientDisconnected();
            connectionSemaphore.release();
            LOG.info("Cliente #{} desconectado ({}). Clientes activos: {}",
                    clientId, remoteAddress, metrics.activeClients());
        }
    }

    private ResponseEnvelope handleLine(String line) {
        try {
            RequestEnvelope request = ProtocolCodec.decode(line, RequestEnvelope.class);
            return dispatcher.dispatch(request);
        } catch (IllegalArgumentException ex) {
            Thread t = Thread.currentThread();
            ExecutionMetadata meta = new ExecutionMetadata(
                    t.getName() + " (id=" + t.threadId() + ")",
                    List.of(),
                    "NONE",
                    0,
                    0L,
                    OffsetDateTime.now().toString());
            return ResponseEnvelope.error("invalid", -1L, null, "INVALID_JSON", ex.getMessage(), meta);
        }
    }

    private void sendResponse(BufferedWriter writer, ResponseEnvelope response) throws IOException {
        String encoded = ProtocolCodec.encode(response);
        synchronized (socketWriteLock) {
            writer.write(encoded);
            writer.write('\n');
            writer.flush();
        }
    }

    /**
     * Lee una línea completa terminada en '\n'. Si el cliente se desconecta a mitad de envío (EOF sin '\n'),
     * descarta el fragmento incompleto retornando null.
     */
    private static String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder sb = new StringBuilder(256);
        int ch;
        while ((ch = reader.read()) != -1) {
            if (ch == '\n') {
                return sb.toString();
            }
            if (ch == '\r') {
                continue;
            }
            if (sb.length() >= MAX_LINE_CHARS) {
                throw new IOException("Mensaje NDJSON excede el límite permitido de " + MAX_LINE_CHARS + " caracteres");
            }
            sb.append((char) ch);
        }
        return null;
    }
}
