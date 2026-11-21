package mx.edu.vacunas.server.repository;

import mx.edu.vacunas.common.model.Paciente;
import mx.edu.vacunas.common.parser.PacienteFileParser;
import mx.edu.vacunas.common.parser.PacienteFileSerializer;
import mx.edu.vacunas.common.parser.ParseResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

/**
 * Repositorio centralizado protegido por un único ReentrantReadWriteLock justo (fair=true)
 * que sincroniza tanto la lista en memoria como la persistencia atómica en pacientes.txt.
 */
public final class PacienteRepository {

    private static final Logger LOG = LoggerFactory.getLogger(PacienteRepository.class);

    private final Path dataFile;
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock(true);
    private List<Paciente> pacientes;

    public PacienteRepository(Path dataFile) throws IOException {
        this.dataFile = Objects.requireNonNull(dataFile, "La ruta del archivo de datos es obligatoria");
        ParseResult initial = PacienteFileParser.parseFile(dataFile);
        for (String warning : initial.warnings()) {
            LOG.warn("Carga inicial {}: {}", dataFile, warning);
        }
        this.pacientes = new ArrayList<>(initial.pacientes());
        LOG.info("Cargados {} pacientes válidos desde {}", this.pacientes.size(), dataFile.toAbsolutePath());
    }

    public Path dataFile() {
        return dataFile;
    }

    public <T> T executeRead(Function<List<Paciente>, T> reader) {
        Objects.requireNonNull(reader);
        rwLock.readLock().lock();
        try {
            return reader.apply(Collections.unmodifiableList(pacientes));
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public <T> T executeWrite(Function<List<Paciente>, T> mutator) {
        Objects.requireNonNull(mutator);
        rwLock.writeLock().lock();
        try {
            List<Paciente> workingCopy = new ArrayList<>(pacientes);
            T result = mutator.apply(workingCopy);
            persistAtomically(workingCopy);
            this.pacientes = workingCopy;
            return result;
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo persistir el archivo de pacientes: " + ex.getMessage(), ex);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    private void persistAtomically(List<Paciente> snapshot) throws IOException {
        Path parent = dataFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path tempFile = dataFile.resolveSibling(dataFile.getFileName().toString() + ".tmp");
        String content = String.join(System.lineSeparator(), PacienteFileSerializer.toLines(snapshot));
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        try {
            try (FileChannel channel = FileChannel.open(
                    tempFile,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }

            try {
                Files.move(tempFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }
}
