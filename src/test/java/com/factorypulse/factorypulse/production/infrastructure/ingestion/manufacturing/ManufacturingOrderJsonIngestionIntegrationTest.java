package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.domain.Priority;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import tools.jackson.core.JacksonException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ManufacturingOrderJsonIngestionIntegrationTest {

    @Autowired
    private ManufacturingOrderJsonIngestion ingestion;

    @Autowired
    private ProductionOrderRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcClient.sql("DELETE FROM production_orders")
                .update();
    }

    @Test
    void shouldIngestValidRecordsAndRejectInvalidRecords() {
        var result = ingestion.ingest(payload());

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 2),
                result
        );

        assertEquals(4L, result.totalProcessed());

        var first = repository.findById(
                new ProductionOrderId("PO-1001")
        ).orElseThrow();

        var fourth = repository.findById(
                new ProductionOrderId("PO-1004")
        ).orElseThrow();

        assertEquals(10, first.quantity());
        assertEquals(20, fourth.quantity());

        assertEquals(Priority.HIGH, first.priority());

        assertTrue(
                repository.findById(
                        new ProductionOrderId("PO-1002")
                ).isEmpty()
        );

        assertTrue(
                repository.findById(
                        new ProductionOrderId("PO-1003")
                ).isEmpty()
        );

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldReplayJsonPayloadIdempotently() {
        String payload = payload();

        var firstResult = ingestion.ingest(payload);

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 2),
                firstResult
        );

        var secondResult = ingestion.ingest(payload);

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 2, 0, 2),
                secondResult
        );

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldNotPersistRecordsFromMalformedJsonDocument() {
        String malformedPayload =
                "[" + jsonRecord("PO-1001", "10") + ", {";

        assertThrows(
                JacksonException.class,
                () -> ingestion.ingest(malformedPayload)
        );

        assertEquals(0L, countOrders());
    }

    private String payload() {
        return """
                [
                    %s,
                    %s,
                    %s,
                    %s
                ]
                """.formatted(
                jsonRecord("PO-1001", "10"),
                jsonRecord("PO-1002", "\"unknown\""),
                jsonRecord("PO-1003", "-5"),
                jsonRecord("PO-1004", "20")
        );
    }

    private String jsonRecord(String orderNumber, String units) {
        return """
                {
                    "order_number": "%s",
                    "product_code": "ENGINE-X100",
                    "units": %s,
                    "scheduled_start": "2027-01-15",
                    "urgency": "high",
                    "state": "planned",
                    "revision": 1,
                    "last_modified": "2026-12-08T10:00:00Z"
                }
                """.formatted(orderNumber, units);
    }

    private long countOrders() {
        return jdbcClient.sql("""
                SELECT COUNT(*)
                FROM production_orders
                """)
                .query(Long.class)
                .single();
    }
}