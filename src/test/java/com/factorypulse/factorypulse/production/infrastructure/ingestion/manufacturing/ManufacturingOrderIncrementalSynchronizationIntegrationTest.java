package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePageDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderJsonDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderChangePageProcessor;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderIngestionCoordinator;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpoint;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ManufacturingOrderIncrementalSynchronizationIntegrationTest {

    private static final String SOURCE_KEY = "manufacturer-incremental-test";

    private static final IngestionFeedKey FEED_KEY =
            new IngestionFeedKey(SOURCE_KEY);

    private static final int PAGE_SIZE = 2;

    private static final String FIRST_ORDER = "PO-INC-1001";
    private static final String SECOND_ORDER = "PO-INC-1002";

    @Autowired
    private ProductionOrderRepository productionOrderRepository;

    @Autowired
    private IngestionCheckpointRepository checkpointRepository;

    @Autowired
    private IngestionRejectionRepository rejectionRepository;

    @Autowired
    private ManufacturingOrderIngestionCoordinator coordinator;

    @Autowired
    private ManufacturingOrderJsonDecoder orderDecoder;

    @Autowired
    private JsonMapper objectMapper;

    @Autowired
    private JdbcClient jdbcClient;

    private ManufacturingOrderHttpClient httpClient;
    private ManufacturingOrderChangePageDecoder pageDecoder;
    private ManufacturingOrderChangePageProcessor pageProcessor;
    private ManufacturingOrderIncrementalSynchronization synchronization;

    @BeforeEach
    void setUp() {
        cleanUp();

        httpClient = mock(ManufacturingOrderHttpClient.class);

        pageDecoder = new ManufacturingOrderChangePageDecoder(
                objectMapper,
                orderDecoder
        );

        pageProcessor = new ManufacturingOrderChangePageProcessor(
                coordinator,
                rejectionRepository
        );

        synchronization = synchronizationUsing(checkpointRepository);
    }

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("""
                        DELETE FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY)
                .update();

        jdbcClient.sql("""
                        DELETE FROM ingestion_checkpoints
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY)
                .update();

        jdbcClient.sql("""
                        DELETE FROM production_orders
                        WHERE id IN (:firstOrder, :secondOrder)
                        """)
                .param("firstOrder", FIRST_ORDER)
                .param("secondOrder", SECOND_ORDER)
                .update();
    }

    @Test
    void shouldSynchronizeSuccessivePages() {
        when(httpClient.fetchChanges(0L, PAGE_SIZE))
                .thenReturn(page(
                        2L,
                        change(1L, FIRST_ORDER, 10, 1L),
                        change(2L, SECOND_ORDER, 20, 1L)
                ));

        when(httpClient.fetchChanges(2L, PAGE_SIZE))
                .thenReturn(page(
                        3L,
                        change(3L, FIRST_ORDER, 50, 2L)
                ));

        when(httpClient.fetchChanges(3L, PAGE_SIZE))
                .thenReturn(page(3L));

        // First execution

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 0),
                synchronization.synchronize()
        );

        assertEquals(2L, currentCheckpoint());

        assertEquals(
                10,
                productionOrderRepository
                        .findById(new ProductionOrderId(FIRST_ORDER))
                        .orElseThrow()
                        .quantity()
        );

        // Second execution

        assertEquals(
                new ManufacturingOrderBatchResult(1, 0, 0, 0, 0),
                synchronization.synchronize()
        );

        assertEquals(3L, currentCheckpoint());

        var updated = productionOrderRepository
                .findById(new ProductionOrderId(FIRST_ORDER))
                .orElseThrow();

        assertEquals(50, updated.quantity());
        assertEquals(2L, updated.sourceVersion());

        // Third execution: no new changes

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                synchronization.synchronize()
        );

        assertEquals(3L, currentCheckpoint());
    }

    @Test
    void shouldPersistRejectionAndAdvanceCheckpoint() {
        when(httpClient.fetchChanges(0L, PAGE_SIZE))
                .thenReturn(page(
                        2L,
                        change(1L, FIRST_ORDER, 10, 1L),
                        change(2L, SECOND_ORDER, 0, 1L)
                ));

        var result = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(1, 0, 0, 0, 1),
                result
        );

        assertEquals(2L, currentCheckpoint());

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(FIRST_ORDER))
                        .isPresent()
        );

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(SECOND_ORDER))
                        .isEmpty()
        );

        assertEquals(1L, countRejections());

        var rejection = jdbcClient.sql("""
                        SELECT sequence, source_order_id, category, status
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY)
                .query()
                .singleRow();

        assertEquals(2L, rejection.get("sequence"));
        assertEquals(SECOND_ORDER, rejection.get("source_order_id"));
        assertEquals("INVALID", rejection.get("category"));
        assertEquals("OPEN", rejection.get("status"));
    }

    @Test
    void shouldNotProcessPageWithInvalidSequenceMetadata() {
        when(httpClient.fetchChanges(0L, PAGE_SIZE))
                .thenReturn(page(
                        1L,
                        change(2L, FIRST_ORDER, 10, 1L),
                        change(1L, SECOND_ORDER, 20, 1L)
                ));

        assertThrows(
                IllegalArgumentException.class,
                synchronization::synchronize
        );

        assertEquals(0L, currentCheckpoint());

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(FIRST_ORDER))
                        .isEmpty()
        );

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(SECOND_ORDER))
                        .isEmpty()
        );

        assertEquals(0L, countRejections());
    }

    @Test
    void shouldSafelyReplayAfterCheckpointFailure() {
        String payload = page(
                2L,
                change(1L, FIRST_ORDER, 10, 1L),
                change(2L, SECOND_ORDER, 0, 1L)
        );

        when(httpClient.fetchChanges(0L, PAGE_SIZE))
                .thenReturn(payload);

        var failure = new IllegalStateException(
                "Simulated checkpoint persistence failure"
        );

        IngestionCheckpointRepository failingCheckpointRepository =
                new IngestionCheckpointRepository() {

                    @Override
                    public IngestionCheckpoint loadOrInitialize(
                            IngestionFeedKey feedKey
                    ) {
                        return checkpointRepository
                                .loadOrInitialize(feedKey);
                    }

                    @Override
                    public boolean advance(
                            IngestionFeedKey feedKey,
                            long expectedSequence,
                            long nextSequence
                    ) {
                        throw failure;
                    }
                };

        var failingSynchronization =
                synchronizationUsing(failingCheckpointRepository);

        // First execution: fails after processing the page

        var exception = assertThrows(
                IllegalStateException.class,
                failingSynchronization::synchronize
        );

        assertSame(failure, exception);

        assertEquals(0L, currentCheckpoint());
        assertEquals(1L, countRejections());

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(FIRST_ORDER))
                        .isPresent()
        );

        // Second execution: replay using the real checkpoint repository

        var result = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 1, 0, 1),
                result
        );

        assertEquals(2L, currentCheckpoint());
        assertEquals(1L, countRejections());

        verify(httpClient, times(2))
                .fetchChanges(0L, PAGE_SIZE);
    }

    @Test
    void shouldQuarantineIdentifierContainingNulAndContinueProcessing() {
        when(httpClient.fetchChanges(0L, PAGE_SIZE))
                .thenReturn(page(
                        2L,
                        change(1L, FIRST_ORDER + "\\u0000", 10, 1L),
                        change(2L, SECOND_ORDER, 20, 1L)
                ));

        var result = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(1, 0, 0, 0, 1),
                result
        );

        assertEquals(2L, currentCheckpoint());

        assertTrue(
                productionOrderRepository
                        .findById(new ProductionOrderId(FIRST_ORDER))
                        .isEmpty()
        );

        var validOrder = productionOrderRepository
                .findById(new ProductionOrderId(SECOND_ORDER))
                .orElseThrow();

        assertEquals(20, validOrder.quantity());
        assertEquals(1L, countRejections());

        var rejection = jdbcClient.sql("""
                        SELECT sequence, source_order_id, category, reason
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY)
                .query()
                .singleRow();

        assertEquals(1L, rejection.get("sequence"));
        assertEquals(FIRST_ORDER + "\\u0000", rejection.get("source_order_id"));
        assertEquals("INVALID", rejection.get("category"));

        assertTrue(
                rejection.get("reason").toString().contains("NUL")
        );
    }

    private ManufacturingOrderIncrementalSynchronization synchronizationUsing(
            IngestionCheckpointRepository repository
    ) {
        return new ManufacturingOrderIncrementalSynchronization(
                httpClient,
                pageDecoder,
                pageProcessor,
                repository,
                SOURCE_KEY,
                PAGE_SIZE
        );
    }

    private long currentCheckpoint() {
        return checkpointRepository
                .loadOrInitialize(FEED_KEY)
                .lastProcessedSequence();
    }

    private long countRejections() {
        return jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY)
                .query(Long.class)
                .single();
    }

    private String page(long nextSequence, String... changes) {
        return """
                {
                    "next_sequence": %d,
                    "changes": [%s]
                }
                """.formatted(
                nextSequence,
                String.join(",", changes)
        );
    }

    private String change(
            long sequence,
            String orderNumber,
            int quantity,
            long revision
    ) {
        return """
                {
                    "sequence": %d,
                    "order": {
                        "order_number": "%s",
                        "product_code": "ENGINE-X100",
                        "units": %d,
                        "scheduled_start": "2027-01-15",
                        "urgency": "normal",
                        "state": "planned",
                        "revision": %d,
                        "last_modified": "2026-12-10T10:00:00Z"
                    }
                }
                """.formatted(
                sequence,
                orderNumber,
                quantity,
                revision
        );
    }


}