package mx.edu.vacunas.client.core;

/**
 * Excepción de capa cliente para errores de red, protocolo o validación remota.
 */
public class ClientException extends RuntimeException {

    private final String errorCode;

    public ClientException(String message) {
        this("CLIENT_ERROR", message, null);
    }

    public ClientException(String message, Throwable cause) {
        this("CLIENT_ERROR", message, cause);
    }

    public ClientException(String errorCode, String message) {
        this(errorCode, message, null);
    }

    public ClientException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String errorCode() {
        return errorCode;
    }
}
