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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

/**
 * Repositorio centralizado protegido por un único ReentrantReadWriteLock justo (fair=true):
 * mantiene en RAM un arreglo inmutable indexado (ArrayList -> ChunkSlice O(1)) junto con una
 * tabla hash normalizada O(1) para localizar claves sin comas ni acentos, sincronizando cada
 * escritura de forma atómica hacia pacientes.txt (.tmp + FileChannel.force + ATOMIC_MOVE).
 */
public final class PacienteRepository {

    private static final Logger LOG = LoggerFactory.getLogger(PacienteRepository.class);

    private final Path dataFile;
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock(true);
    private List<Paciente> pacientes;
    private Map<String, Integer> normalizedIndex;

    public PacienteRepository(Path dataFile) throws IOException {
        this.dataFile = Objects.requireNonNull(dataFile, "La ruta del archivo de datos es obligatoria");
        ParseResult initial = PacienteFileParser.parseFile(dataFile);
        for (String warning : initial.warnings()) {
            LOG.warn("Carga inicial {}: {}", dataFile, warning);
        }
        this.pacientes = Collections.unmodifiableList(new ArrayList<>(initial.pacientes()));
        this.normalizedIndex = buildNormalizedIndex(this.pacientes);
        LOG.info("Cargados {} pacientes válidos desde {}", this.pacientes.size(), dataFile.toAbsolutePath());
    }

    public Path dataFile() {
        return dataFile;
    }

    public int findIndexByNormalizedKey(String normalizedKey) {
        if (normalizedKey == null || normalizedKey.isEmpty()) {
            return -1;
        }
        rwLock.readLock().lock();
        try {
            Integer idx = normalizedIndex.get(normalizedKey);
            return idx != null ? idx : -1;
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public <T> T executeRead(Function<List<Paciente>, T> reader) {
        Objects.requireNonNull(reader);
        rwLock.readLock().lock();
        try {
            return reader.apply(pacientes);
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
            this.pacientes = Collections.unmodifiableList(workingCopy);
            this.normalizedIndex = buildNormalizedIndex(this.pacientes);
            return result;
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo persistir el archivo de pacientes: " + ex.getMessage(), ex);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    private static Map<String, Integer> buildNormalizedIndex(List<Paciente> list) {
        Map<String, Integer> index = new HashMap<>(Math.max(16, list.size() * 2));
        for (int i = 0; i < list.size(); i++) {
            index.putIfAbsent(list.get(i).claveOrden(), i);
        }
        return Collections.unmodifiableMap(index);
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
