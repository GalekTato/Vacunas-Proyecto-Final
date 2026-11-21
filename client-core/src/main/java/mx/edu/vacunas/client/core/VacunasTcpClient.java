package mx.edu.vacunas.client.core;

import mx.edu.vacunas.common.protocol.OperationType;
import mx.edu.vacunas.common.protocol.ProtocolCodec;
import mx.edu.vacunas.common.protocol.RequestEnvelope;
import mx.edu.vacunas.common.protocol.ResponseEnvelope;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cliente TCP persistente NDJSON con secuencia FIFO, consultas de estado lock-free
 * (para no bloquear el EDT de Swing) y validación estricta de retorno ordenado.
 */
public final class VacunasTcpClient implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 15000;

    private final String clientLabel;
    private final AtomicLong sequenceGenerator = new AtomicLong(0);
    private final Object ioLock = new Object();

    private volatile String host;
    private volatile int port;
    private volatile Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;

    public VacunasTcpClient(String clientLabel) {
        this.clientLabel = (clientLabel == null || clientLabel.isBlank()) ? "VacunasClient" : clientLabel.trim();
    }

    public void connect(String host, int port) {
        if (host == null || host.isBlank()) {
            throw new ClientException("El host del servidor no puede estar vacío");
        }
        if (port < 1 || port > 65535) {
            throw new ClientException("Puerto inválido: " + port);
        }
        disconnect();
        synchronized (ioLock) {
            try {
                Socket sock = new Socket();
                sock.setTcpNoDelay(true);
                sock.setKeepAlive(true);
                sock.setSoTimeout(READ_TIMEOUT_MS);
                sock.connect(new InetSocketAddress(host.trim(), port), CONNECT_TIMEOUT_MS);

                this.host = host.trim();
                this.port = port;
                this.reader = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                this.writer = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8));
                this.socket = sock;
            } catch (IOException ex) {
                disconnect();
                throw new ClientException(
                        "No se pudo conectar al servidor " + host + ":" + port + " (" + ex.getMessage() + ")", ex);
            }
        }
    }

    /**
     * Cierra el socket de inmediato (desbloqueando cualquier lectura en curso) y limpia streams.
     */
    public void disconnect() {
        Socket currentSocket = this.socket;
        this.socket = null;
        closeQuietly(currentSocket);
        synchronized (ioLock) {
            closeQuietly(reader);
            closeQuietly(writer);
            closeQuietly(socket);
            reader = null;
            writer = null;
            socket = null;
        }
    }

    public boolean isConnected() {
        Socket s = this.socket;
        return s != null && s.isConnected() && !s.isClosed();
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public ResponseEnvelope send(OperationType operation, Object payload) {
        Objects.requireNonNull(operation, "La operación es obligatoria");
        synchronized (ioLock) {
            if (!isConnected()) {
                throw new ClientException("No hay conexión activa con el servidor");
            }

            long seq = sequenceGenerator.incrementAndGet();
            String reqId = clientLabel + "-" + seq;
            RequestEnvelope request = new RequestEnvelope(
                    reqId,
                    seq,
                    operation,
                    clientLabel,
                    ProtocolCodec.toJsonNode(payload));

            try {
                writer.write(ProtocolCodec.encode(request));
                writer.write('\n');
                writer.flush();

                String responseLine = reader.readLine();
                if (responseLine == null) {
                    disconnect();
                    throw new ClientException("El servidor cerró la conexión inesperadamente");
                }
                ResponseEnvelope response = ProtocolCodec.decode(responseLine, ResponseEnvelope.class);
                if (!reqId.equals(response.requestId()) || seq != response.sequence()) {
                    throw new ClientException(
                            "Respuesta fuera de orden: esperado (" + reqId + ", seq=" + seq + ") "
                                    + "pero llegó (" + response.requestId() + ", seq=" + response.sequence() + ")");
                }
                return response;
            } catch (IOException ex) {
                disconnect();
                throw new ClientException("Error de comunicación TCP: " + ex.getMessage(), ex);
            }
        }
    }

    @Override
    public void close() {
        disconnect();
    }

    private static void closeQuietly(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
            }
        }
    }
}
