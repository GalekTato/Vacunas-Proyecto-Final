package mx.edu.vacunas.server;

import mx.edu.vacunas.server.repository.PacienteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

/**
 * Punto de entrada CLI del Servidor Central.
 */
public final class ServerMain {

    private static final Logger LOG = LoggerFactory.getLogger(ServerMain.class);

    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        String bindHost = "0.0.0.0";
        int port = 5050;
        Path dataFile = Path.of("server/data/pacientes.txt");
        int workers = 8;
        int maxClients = 64;
        int partitions = 4;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--bind" -> bindHost = nextValue(args, ++i, "--bind");
                case "--port" -> port = Integer.parseInt(nextValue(args, ++i, "--port"));
                case "--data-file" -> dataFile = Path.of(nextValue(args, ++i, "--data-file"));
                case "--workers" -> workers = Integer.parseInt(nextValue(args, ++i, "--workers"));
                case "--max-clients" -> maxClients = Integer.parseInt(nextValue(args, ++i, "--max-clients"));
                case "--partitions" -> partitions = Integer.parseInt(nextValue(args, ++i, "--partitions"));
                case "--help", "-h" -> {
                    printUsage();
                    return;
                }
                default -> throw new IllegalArgumentException("Argumento desconocido: " + arg);
            }
        }

        PacienteRepository repository = new PacienteRepository(dataFile);
        VacunasServer server = new VacunasServer(bindHost, port, repository, workers, maxClients, partitions);
        CountDownLatch stopLatch = new CountDownLatch(1);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.info("Señal de apagado recibida, cerrando servidor...");
            server.stop();
            stopLatch.countDown();
        }, "server-shutdown-hook"));

        server.start();
        stopLatch.await();
    }

    private static String nextValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Falta el valor para " + flag);
        }
        return args[index];
    }

    private static void printUsage() {
        System.out.println("""
                Uso: java -jar vacunas-server.jar [opciones]
                  --bind <ip>            Dirección de escucha (default: 0.0.0.0)
                  --port <puerto>        Puerto TCP (default: 5050)
                  --data-file <ruta>     Ruta a pacientes.txt (default: server/data/pacientes.txt)
                  --workers <n>          Tamaño del pool interno (default: 8, mínimo: 8)
                  --max-clients <n>      Máximo de clientes simultáneos (default: 64)
                  --partitions <k>       Particiones internas por operación (default: 4, mínimo: 2)
                """);
    }
}
