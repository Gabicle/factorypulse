package com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderStatus;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDecodingException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class PurchaseOrderCsvIngestionIntegrationTest {

    private static final String HEADER =
            "purchase_order_id,supplier_id,component_id,"
                    + "ordered_quantity,received_quantity,"
                    + "expected_delivery_date,status,source_version,"
                    + "source_updated_at\n";

    @Autowired
    private PurchaseOrderCsvIngestion ingestion;

    @Autowired
    private PurchaseOrderRepository repository;

    @Test
    void shouldImportAndReplayPurchaseOrder() {
        String payload = HEADER + """
                PUR-1001,SUP-001,BR-208,500,0,2027-01-15,open,1,2026-12-12T10:00:00Z
                """;

        assertEquals(
                new PurchaseOrderBatchResult(1, 0, 0, 0, 0),
                ingestion.ingest(payload)
        );

        assertEquals(
                new PurchaseOrderBatchResult(0, 0, 1, 0, 0),
                ingestion.ingest(payload)
        );

        var stored = repository.findById(
                new PurchaseOrderId("PUR-1001")
        ).orElseThrow();

        assertEquals(500L, stored.expectedRemainingQuantity());
        assertEquals(PurchaseOrderStatus.OPEN, stored.status());
    }

    @Test
    void shouldApplyNewerDeliveryInformation() {
        ingestion.ingest(HEADER + """
                PUR-1001,SUP-001,BR-208,500,0,2027-01-15,OPEN,1,2026-12-12T10:00:00Z
                """);

        var result = ingestion.ingest(HEADER + """
                PUR-1001,SUP-001,BR-208,500,100,2027-01-20,PARTIALLY_RECEIVED,2,2026-12-12T11:00:00Z
                """);

        assertEquals(
                new PurchaseOrderBatchResult(1, 0, 0, 0, 0),
                result
        );

        var stored = repository.findById(
                new PurchaseOrderId("PUR-1001")
        ).orElseThrow();

        assertEquals(400L, stored.expectedRemainingQuantity());
        assertEquals(LocalDate.of(2027, 1, 20),
                stored.expectedDeliveryDate());
        assertEquals(2L, stored.sourceVersion());
    }

    @Test
    void shouldContinueAfterInvalidRecords() {
        String payload = HEADER + """
                BAD-1,SUP-001,BR-208,500,100,2027-01-15,OPEN,1,2026-12-12T10:00:00Z
                BAD-2,SUP-001,BR-208,500,0,invalid,OPEN,1,2026-12-12T10:00:00Z
                PUR-1001,SUP-001,BR-208,500,0,2027-01-15,OPEN,1,2026-12-12T10:00:00Z
                """;

        assertEquals(
                new PurchaseOrderBatchResult(1, 0, 0, 0, 2),
                ingestion.ingest(payload)
        );
    }

    @Test
    void shouldRejectIncorrectHeaders() {
        assertThrows(
                CsvDecodingException.class,
                () -> ingestion.ingest("id,quantity\nPUR-1001,500")
        );
    }

    @Test
    void shouldRejectMalformedFileBeforeWriting() {
        String payload = HEADER
                + "PUR-1001,SUP-001,BR-208,500,0,2027-01-15,OPEN,1,2026-12-12T10:00:00Z\n"
                + "\"unclosed";

        assertThrows(
                CsvDecodingException.class,
                () -> ingestion.ingest(payload)
        );

        assertTrue(repository.findById(
                new PurchaseOrderId("PUR-1001")
        ).isEmpty());
    }
}