package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class InventoryCsvIngestionIntegrationTest {

    private static final String HEADER =
            "component_id,on_hand_quantity,reserved_quantity,"
                    + "rejected_quantity,source_version,source_updated_at\n";

    @Autowired
    private InventoryCsvIngestion ingestion;

    @Autowired
    private InventoryRepository repository;

    @Test
    void shouldProcessMixedInventoryOutcomes() {
        String payload = HEADER + """
                BR-208,1000,250,50,1,2026-12-12T10:00:00Z
                BR-208,800,250,50,2,2026-12-12T11:00:00Z
                BR-208,1000,250,50,1,2026-12-12T10:00:00Z
                BR-208,800,250,50,2,2026-12-12T11:00:00Z
                BR-208,900,250,50,2,2026-12-12T11:00:00Z
                INVALID,-10,0,0,1,2026-12-12T10:00:00Z
                BL-100,500,100,20,1,2026-12-12T10:00:00Z
                """;

        var result = ingestion.ingest(payload);

        assertEquals(
                new InventoryBatchResult(3, 1, 1, 1, 1),
                result
        );

        var stored = repository.findByComponentId(
                new ComponentId("BR-208")
        ).orElseThrow();

        assertEquals(2L, stored.sourceVersion());
        assertEquals(800L, stored.onHandQuantity());
        assertEquals(500L, stored.availableQuantity());
    }

    @Test
    void shouldReplayFileIdempotently() {
        String payload = HEADER + """
                BR-208,1000,250,50,1,2026-12-12T10:00:00Z
                """;

        assertEquals(
                new InventoryBatchResult(1, 0, 0, 0, 0),
                ingestion.ingest(payload)
        );

        assertEquals(
                new InventoryBatchResult(0, 0, 1, 0, 0),
                ingestion.ingest(payload)
        );
    }

    @Test
    void shouldContinueAfterInvalidRecords() {
        String payload = HEADER + """
                BAD-1,abc,0,0,1,2026-12-12T10:00:00Z
                BAD-2,100,0,0,1,invalid-timestamp
                BAD-3,100,0
                BAD-4,100,80,40,1,2026-12-12T10:00:00Z
                BR-208,1000,250,50,1,2026-12-12T10:00:00Z
                """;

        assertEquals(
                new InventoryBatchResult(1, 0, 0, 0, 4),
                ingestion.ingest(payload)
        );

        assertTrue(repository.findByComponentId(
                new ComponentId("BR-208")
        ).isPresent());
    }

    @Test
    void shouldRejectIncorrectHeaders() {
        String payload = """
                component,quantity,version
                BR-208,1000,1
                """;

        assertThrows(IllegalArgumentException.class,
                () -> ingestion.ingest(payload));
    }

    @Test
    void shouldRejectMalformedFileBeforePersistingRecords() {
        String payload = HEADER
                + "BR-208,1000,250,50,1,2026-12-12T10:00:00Z\n"
                + "\"unclosed";

        assertThrows(IllegalArgumentException.class,
                () -> ingestion.ingest(payload));

        assertTrue(repository.findByComponentId(
                new ComponentId("BR-208")
        ).isEmpty());
    }

    @Test
    void shouldDecodeQuotedFieldsAndNormalizeTimestamp() {
        String payload = HEADER + """
                "BR,208",1000,250,50,1,2026-12-12T10:00:00.123456789Z
                """;

        assertEquals(
                new InventoryBatchResult(1, 0, 0, 0, 0),
                ingestion.ingest(payload)
        );

        var stored = repository.findByComponentId(
                new ComponentId("BR,208")
        ).orElseThrow();

        assertEquals(
                Instant.parse("2026-12-12T10:00:00.123456Z"),
                stored.sourceUpdatedAt()
        );
    }
}