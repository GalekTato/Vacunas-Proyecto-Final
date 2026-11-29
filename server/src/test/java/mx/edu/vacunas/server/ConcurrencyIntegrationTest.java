package mx.edu.vacunas.server;

import mx.edu.vacunas.common.model.TipoVacuna;
import mx.edu.vacunas.common.parser.PacienteFileParser;
import mx.edu.vacunas.common.protocol.*;
import mx.edu.vacunas.common.protocol.dto.*;
import mx.edu.vacunas.server.repository.PacienteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class ConcurrencyIntegrationTest {

    private static Path resolveSeedFile() {
        Path direct = Path.of("src/test/resources/pacientes-seed.txt");
        if (Files.exists(direct)) {
            return direct;
        }
        Path fromRoot = Path.of("server/src/test/resources/pacientes-seed.txt");
        if (Files.exists(fromRoot)) {
            return fromRoot;
        }
        throw new IllegalStateException("No se encontró pacientes-seed.txt");
    }

    @Test
    void handles12ConcurrentClientsAndExcludesPingFromRequestMetrics(@TempDir Path tempDir) throws Exception {
        Path dataFile = tempDir.resolve("pacientes.txt");
        Files.copy(resolveSeedFile(), dataFile);

        PacienteRepository repository = new PacienteRepository(dataFile);
        try (VacunasServer server = new VacunasServer("127.0.0.1", 0, repository, 8, 32, 4)) {
            server.start();
            int port = server.port();

            int clientCount = 12;
            ExecutorService clientExec = Executors.newFixedThreadPool(clientCount);
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<ClientReport>> futures = new ArrayList<>();

            for (int c = 0; c < clientCount; c++) {
                final int clientIdx = c;
                futures.add(clientExec.submit(() -> runClientWorkload(port, clientIdx, startGate)));
            }

            startGate.countDown();
            List<ClientReport> reports = new ArrayList<>();
            for (Future<ClientReport> future : futures) {
                reports.add(future.get(20, TimeUnit.SECONDS));
            }
            clientExec.shutdownNow();

            Set<String> handlerThreads = new HashSet<>();
            for (ClientReport report : reports) {
                assertTrue(report.errors().isEmpty(), "Errores en cliente: " + report.errors());
                assertEquals(6, report.sequences().size());
                assertEquals(List.of(1L, 2L, 3L, 4L, 5L, 6L), report.sequences());
                handlerThreads.addAll(report.handlerThreads());
                assertEquals(1, report.handlerThreads().size(),
                        "Cada conexión TCP debe mantenerse en su propio hilo dedicado");
            }
            assertEquals(clientCount, handlerThreads.size(),
                    "Cada uno de los 12 clientes debe tener un hilo handler distinto");

            // 15 iniciales + 4 altas (clientes 0, 3, 6, 9) = 19 pacientes
            assertEquals(19, PacienteFileParser.parseFile(dataFile).pacientes().size());

            // Bugfix #4: verificar que PING_STATUS NO incrementa totalRequests/readRequests/writeRequests
            try (Socket probe = new Socket("127.0.0.1", port);
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(probe.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter writer = new BufferedWriter(
                         new OutputStreamWriter(probe.getOutputStream(), StandardCharsets.UTF_8))) {

                ServerStatusResponse s1 = sendPing(writer, reader, "ping-1", 1L);
                long initialTotal = s1.totalRequests();
                long initialReads = s1.readRequests();
                long initialWrites = s1.writeRequests();

                for (int i = 2; i <= 5; i++) {
                    ServerStatusResponse next = sendPing(writer, reader, "ping-" + i, i);
                    assertEquals(initialTotal, next.totalRequests(), "PING no debe incrementar totalRequests");
                    assertEquals(initialReads, next.readRequests(), "PING no debe incrementar readRequests");
                    assertEquals(initialWrites, next.writeRequests(), "PING no debe incrementar writeRequests");
                }

                // Una consulta real de lectura SÍ debe incrementar readRequests y totalRequests en 1
                RequestEnvelope readReq = new RequestEnvelope(
                        "ping-6", 6L, OperationType.LIST_PATIENT_NAMES, "ProbeClient", null);
                writer.write(ProtocolCodec.encode(readReq) + "\n");
                writer.flush();
                ResponseEnvelope readResp = ProtocolCodec.decode(reader.readLine(), ResponseEnvelope.class);
                assertTrue(readResp.isOk());

                ServerStatusResponse afterRead = sendPing(writer, reader, "ping-7", 7L);
                assertEquals(initialTotal + 1, afterRead.totalRequests());
                assertEquals(initialReads + 1, afterRead.readRequests());
                assertEquals(initialWrites, afterRead.writeRequests());
            }

            // Desconexión abrupta a medio mensaje + UTF-8 + rechazo de duplicado
            try (Socket abrupt = new Socket("127.0.0.1", port)) {
                abrupt.getOutputStream().write("{\"requestId\":\"trunc".getBytes(StandardCharsets.UTF_8));
                abrupt.getOutputStream().flush();
            }

            try (Socket utf8Client = new Socket("127.0.0.1", port);
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(utf8Client.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter writer = new BufferedWriter(
                         new OutputStreamWriter(utf8Client.getOutputStream(), StandardCharsets.UTF_8))) {

                RequestEnvelope utf8Add = new RequestEnvelope(
                        "utf8-1",
                        1L,
                        OperationType.ADD_PATIENT,
                        "UTF8Client",
                        ProtocolCodec.toJsonNode(new AddPatientRequest(
                                "Ángel, Núñez, Peña",
                                "29/02/2024",
                                List.of(new VacunaDto("meningococo B", "15/03/2024")),
                                List.of()
                        ))
                );
                writer.write(ProtocolCodec.encode(utf8Add) + "\n");
                writer.flush();
                ResponseEnvelope addResp = ProtocolCodec.decode(reader.readLine(), ResponseEnvelope.class);
                assertTrue(addResp.isOk(), addResp.errorMessage());

                RequestEnvelope dupAdd = new RequestEnvelope(
                        "utf8-2",
                        2L,
                        OperationType.ADD_PATIENT,
                        "UTF8Client",
                        utf8Add.payload()
                );
                writer.write(ProtocolCodec.encode(dupAdd) + "\n");
                writer.flush();
                ResponseEnvelope dupResp = ProtocolCodec.decode(reader.readLine(), ResponseEnvelope.class);
                assertFalse(dupResp.isOk());
                assertEquals("BAD_REQUEST", dupResp.errorCode());

                // Agenda TCP solo por paciente sin comas ni acentos y ANY_DATE
                RequestEnvelope agendaReq = new RequestEnvelope(
                        "utf8-3",
                        3L,
                        OperationType.UPCOMING_VACCINE_NEXT_7_DAYS,
                        "UTF8Client",
                        ProtocolCodec.toJsonNode(new UpcomingNext7DaysRequest(
                                "Gael Razo Montañez", null, null, AgendaDateMode.ANY_DATE))
                );
                writer.write(ProtocolCodec.encode(agendaReq) + "\n");
                writer.flush();
                ResponseEnvelope agendaResp = ProtocolCodec.decode(reader.readLine(), ResponseEnvelope.class);
                assertTrue(agendaResp.isOk(), agendaResp.errorMessage());
                UpcomingNext7DaysResponse agendaData = ProtocolCodec.fromJsonNode(
                        agendaResp.data(), UpcomingNext7DaysResponse.class);
                assertEquals(1, agendaData.totalMatched());
                assertEquals("Gael Razo Montanez", agendaData.items().getFirst().nombre());
            }

            assertEquals(20, PacienteFileParser.parseFile(dataFile).pacientes().size());
        }
    }

    private static ServerStatusResponse sendPing(BufferedWriter writer, BufferedReader reader, String id, long seq)
            throws IOException {
        RequestEnvelope req = new RequestEnvelope(id, seq, OperationType.PING_STATUS, "ProbeClient", null);
        writer.write(ProtocolCodec.encode(req) + "\n");
        writer.flush();
        ResponseEnvelope resp = ProtocolCodec.decode(reader.readLine(), ResponseEnvelope.class);
        assertTrue(resp.isOk());
        return ProtocolCodec.fromJsonNode(resp.data(), ServerStatusResponse.class);
    }

    private record ClientReport(List<Long> sequences, Set<String> handlerThreads, List<String> errors) {
    }

    private static ClientReport runClientWorkload(int port, int clientIdx, CountDownLatch startGate) throws Exception {
        startGate.await();
        List<Long> sequences = new ArrayList<>();
        Set<String> handlerThreads = new HashSet<>();
        List<String> errors = new ArrayList<>();

        try (Socket socket = new Socket("127.0.0.1", port);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {

            socket.setSoTimeout(10_000);

            for (long seq = 1; seq <= 6; seq++) {
                String reqId = "c" + clientIdx + "-" + seq;
                RequestEnvelope req = buildRequest(clientIdx, seq, reqId);
                writer.write(ProtocolCodec.encode(req));
                writer.write('\n');
                writer.flush();

                String line = reader.readLine();
                assertNotNull(line, "Respuesta nula del servidor");
                ResponseEnvelope resp = ProtocolCodec.decode(line, ResponseEnvelope.class);
                if (!resp.isOk()) {
                    errors.add(resp.errorCode() + ": " + resp.errorMessage());
                }
                if (!reqId.equals(resp.requestId())) {
                    errors.add("requestId esperado=" + reqId + " recibido=" + resp.requestId());
                }
                if (resp.meta() == null || resp.meta().clientHandlerThread() == null) {
                    errors.add("Falta metadata en secuencia " + seq);
                } else {
                    handlerThreads.add(resp.meta().clientHandlerThread());
                    if (resp.meta().partitions() < 2) {
                        errors.add("Particiones < 2 en secuencia " + seq);
                    }
                    if (resp.meta().workerThreads().size() < 2) {
                        errors.add("Hilos workers < 2 en secuencia " + seq + ": " + resp.meta().workerThreads());
                    }
                }
                sequences.add(resp.sequence());
            }
        }
        return new ClientReport(sequences, handlerThreads, errors);
    }

    private static RequestEnvelope buildRequest(int clientIdx, long seq, String reqId) {
        if (seq == 3 && clientIdx % 3 == 0) {
            return new RequestEnvelope(
                    reqId,
                    seq,
                    OperationType.ADD_PATIENT,
                    "StressClient-" + clientIdx,
                    ProtocolCodec.toJsonNode(new AddPatientRequest(
                            "Paciente Concurrente " + clientIdx,
                            "15/05/2022",
                            List.of(new VacunaDto("bcg", "20/05/2022")),
                            List.of()
                    ))
            );
        }
        if (seq == 5 && clientIdx % 3 == 0) {
            return new RequestEnvelope(
                    reqId,
                    seq,
                    OperationType.REGISTER_APPLIED_VACCINE,
                    "StressClient-" + clientIdx,
                    ProtocolCodec.toJsonNode(new RegisterVaccineRequest(
                            "Paciente Concurrente " + clientIdx,
                            "polio",
                            "10/10/2026",
                            false
                    ))
            );
        }
        if (seq == 6 && clientIdx % 3 == 0) {
            return new RequestEnvelope(
                    reqId,
                    seq,
                    OperationType.MODIFY_OR_DELETE_VACCINE,
                    "StressClient-" + clientIdx,
                    ProtocolCodec.toJsonNode(new ModifyVaccineRequest(
                            "Paciente Concurrente " + clientIdx,
                            TipoVacuna.APLICADA,
                            1,
                            VaccineAction.UPDATE,
                            "polio IPV",
                            "11/10/2026"
                    ))
            );
        }
        if (seq % 3 == 1) {
            return new RequestEnvelope(
                    reqId,
                    seq,
                    OperationType.LIST_PATIENTS_PAGINATED,
                    "StressClient-" + clientIdx,
                    ProtocolCodec.toJsonNode(new PaginatedPatientsRequest(1, 5))
            );
        }
        if (seq % 3 == 2) {
            return new RequestEnvelope(
                    reqId,
                    seq,
                    OperationType.APPLIED_VACCINES_CURRENT_MONTH,
                    "StressClient-" + clientIdx,
                    ProtocolCodec.toJsonNode(new MonthlyVaccinesRequest("15/10/2026"))
            );
        }
        return new RequestEnvelope(
                reqId,
                seq,
                OperationType.STATS_APPLIED_LAST_WEEK,
                "StressClient-" + clientIdx,
                ProtocolCodec.toJsonNode(new MonthlyVaccinesRequest("08/10/2026"))
        );
    }
}
