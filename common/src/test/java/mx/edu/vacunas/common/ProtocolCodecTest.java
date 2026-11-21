package mx.edu.vacunas.common;

import mx.edu.vacunas.common.protocol.*;
import mx.edu.vacunas.common.protocol.dto.PaginatedPatientsRequest;
import mx.edu.vacunas.common.protocol.dto.VacunaDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProtocolCodecTest {

    @Test
    void encodesSingleLineNdjsonAndDecodesBack() {
        RequestEnvelope req = new RequestEnvelope(
                "c1-0001",
                1L,
                OperationType.LIST_PATIENTS_PAGINATED,
                "TestClient",
                ProtocolCodec.toJsonNode(new PaginatedPatientsRequest(2, 5))
        );

        String line = ProtocolCodec.encode(req);
        assertFalse(line.contains("\n"));
        assertFalse(line.contains("\r"));

        RequestEnvelope decoded = ProtocolCodec.decode(line, RequestEnvelope.class);
        assertEquals(req.requestId(), decoded.requestId());
        assertEquals(req.sequence(), decoded.sequence());
        assertEquals(OperationType.LIST_PATIENTS_PAGINATED, decoded.operation());
        PaginatedPatientsRequest payload = ProtocolCodec.fromJsonNode(decoded.payload(), PaginatedPatientsRequest.class);
        assertEquals(2, payload.page());
        assertEquals(5, payload.pageSize());
    }

    @Test
    void encodesAndDecodesResponseEnvelopeWithMetadata() {
        ExecutionMetadata meta = new ExecutionMetadata(
                "client-handler-1 (id=21)",
                List.of("worker-pool-1 (id=30)", "worker-pool-2 (id=31)"),
                "READ",
                2,
                4L,
                "2026-11-21T14:15:00"
        );
        ResponseEnvelope resp = ResponseEnvelope.ok(
                "c1-0002",
                2L,
                OperationType.APPLIED_VACCINES_CURRENT_MONTH,
                meta,
                ProtocolCodec.toJsonNode(new VacunaDto("sarampion", "07/10/2026"))
        );

        String line = ProtocolCodec.encode(resp);
        assertFalse(line.contains("\n"));

        ResponseEnvelope decoded = ProtocolCodec.decode(line, ResponseEnvelope.class);
        assertTrue(decoded.isOk());
        assertEquals(2L, decoded.sequence());
        assertEquals(2, decoded.meta().workerThreads().size());
        VacunaDto dto = ProtocolCodec.fromJsonNode(decoded.data(), VacunaDto.class);
        assertEquals("sarampion", dto.nombre());
        assertEquals("07/10/2026", dto.fecha());
    }
}
