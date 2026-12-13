package com.factorypulse.factorypulse.procurement.application;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryEstimateRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome;
import com.factorypulse.factorypulse.procurement.domain.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessingResult.*;
import static com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class SupplierDeliveryEventProcessorIntegrationTest {

    private static final SupplierId SUPPLIER_ID =
            new SupplierId("SUP-001");

    private static final LocalDate DELIVERY_DATE =
            LocalDate.of(2027, 1, 22);

    private static final Instant OCCURRED_AT =
            Instant.parse("2026-12-13T10:00:00Z");

    private final PurchaseOrderId orderId =
            new PurchaseOrderId("PUR-" + UUID.randomUUID());

    @Autowired
    private SupplierDeliveryEventProcessor processor;

    @Autowired
    private SupplierDeliveryInboxRepository inboxRepository;

    @Autowired
    private SupplierDeliveryEstimateRepository estimateRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @AfterEach
    void cleanUp() {

        jdbcClient.sql("""
                        DELETE FROM supplier_delivery_inbox
                        WHERE purchase_order_id = :orderId
                        """)
                .param("orderId", orderId.value())
                .update();

        jdbcClient.sql("""
                        DELETE FROM supplier_delivery_estimates
                        WHERE purchase_order_id = :orderId
                        """)
                .param("orderId", orderId.value())
                .update();
    }

    @Test
    void shouldProcessAndRecordNewEvent() {

        var event = event(1L, DELIVERY_DATE);

        assertEquals(
                new Processed(APPLIED),
                processor.process(event)
        );

        assertInboxOutcome(event, APPLIED);

        assertEquals(event.estimate(), storedEstimate());
    }

    @Test
    void shouldRecognizePreviouslyProcessedEvent() {

        var event = event(1L, DELIVERY_DATE);

        assertEquals(
                new Processed(APPLIED),
                processor.process(event)
        );

        assertEquals(
                new DuplicateEvent(APPLIED),
                processor.process(event)
        );

        assertInboxOutcome(event, APPLIED);

        assertEquals(event.estimate(), storedEstimate());
    }

    @Test
    void shouldDetectEventIdentityConflict() {

        var original = event(1L, DELIVERY_DATE);

        processor.process(original);

        var conflicting = new SupplierDeliveryEvent(
                original.eventId(),
                new SupplierDeliveryEstimate(
                        orderId,
                        SUPPLIER_ID,
                        DELIVERY_DATE.plusDays(7),
                        2L,
                        OCCURRED_AT.plusSeconds(2)
                )
        );

        assertEquals(
                new EventIdConflict(original.eventId()),
                processor.process(conflicting)
        );

        assertInboxOutcome(original, APPLIED);

        assertEquals(original.estimate(), storedEstimate());
    }

    @Test
    void shouldRecordStaleEventOutcome() {

        var newer = event(2L, DELIVERY_DATE.plusDays(7));
        var older = event(1L, DELIVERY_DATE);

        processor.process(newer);

        assertEquals(
                new Processed(STALE),
                processor.process(older)
        );

        assertInboxOutcome(older, STALE);

        assertEquals(newer.estimate(), storedEstimate());
    }

    @Test
    void shouldDetectDuplicateSnapshotWithDifferentEventId() {

        var original = event(1L, DELIVERY_DATE);

        var duplicate = new SupplierDeliveryEvent(
                UUID.randomUUID(),
                original.estimate()
        );

        processor.process(original);

        assertEquals(
                new Processed(DUPLICATE),
                processor.process(duplicate)
        );

        assertInboxOutcome(original, APPLIED);
        assertInboxOutcome(duplicate, DUPLICATE);

        assertEquals(original.estimate(), storedEstimate());
    }

    @Test
    void shouldRecordConflictingSnapshotOutcome() {

        var original = event(1L, DELIVERY_DATE);

        var conflicting = event(
                1L,
                DELIVERY_DATE.plusDays(7)
        );

        processor.process(original);

        assertEquals(
                new Processed(CONFLICT),
                processor.process(conflicting)
        );

        assertInboxOutcome(conflicting, CONFLICT);

        assertEquals(original.estimate(), storedEstimate());

        assertEquals(
                new DuplicateEvent(CONFLICT),
                processor.process(conflicting)
        );
    }

    @Test
    void shouldRollBackEstimateAndInboxWhenCompletionFails() {

        var event = event(1L, DELIVERY_DATE);

        jdbcClient.sql("""
                ALTER TABLE supplier_delivery_inbox
                ADD CONSTRAINT test_reject_inbox_completion
                CHECK (
                    event_id <> '%s'::uuid
                    OR outcome = 'PENDING'
                )
                """.formatted(event.eventId()))
                .update();

        try {

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> processor.process(event)
            );

            assertTrue(
                    inboxRepository.findById(
                            event.eventId()
                    ).isEmpty()
            );

            assertTrue(
                    estimateRepository
                            .findByPurchaseOrderAndSupplier(
                                    orderId,
                                    SUPPLIER_ID
                            )
                            .isEmpty()
            );

        } finally {

            jdbcClient.sql("""
                    ALTER TABLE supplier_delivery_inbox
                    DROP CONSTRAINT test_reject_inbox_completion
                    """)
                    .update();
        }

        assertEquals(
                new Processed(APPLIED),
                processor.process(event)
        );

        assertInboxOutcome(event, APPLIED);

        assertEquals(event.estimate(), storedEstimate());
    }

    @Test
    void shouldRegisterConcurrentRedeliveriesOnlyOnce() throws Exception {
        var event = event(1L, DELIVERY_DATE);
        var results = processConcurrently(event, event);

        assertTrue(results.contains(new Processed(APPLIED)));
        assertTrue(results.contains(new DuplicateEvent(APPLIED)));
        assertInboxOutcome(event, APPLIED);
        assertEquals(event.estimate(), storedEstimate());
    }

    @Test
    void shouldPreserveTheWinningPayloadWhenConcurrentEventsReuseAnId() throws Exception {
        var first = event(1L, DELIVERY_DATE);
        var second = new SupplierDeliveryEvent(first.eventId(),
                event(2L, DELIVERY_DATE.plusDays(7)).estimate());
        var results = processConcurrently(first, second);

        assertTrue(results.contains(new EventIdConflict(first.eventId())));
        assertTrue(results.contains(new Processed(APPLIED)));
        var winner = results.getFirst().equals(new Processed(APPLIED)) ? first : second;
        assertInboxOutcome(winner, APPLIED);
        assertEquals(winner.estimate(), storedEstimate());
    }

    @Test
    void shouldPreserveTheNewestConcurrentRevision() throws Exception {
        var older = event(1L, DELIVERY_DATE);
        var newer = event(2L, DELIVERY_DATE.plusDays(7));
        var results = processConcurrently(older, newer);

        assertEquals(new Processed(APPLIED), results.getLast());
        var olderResult = assertInstanceOf(Processed.class, results.getFirst());
        assertTrue(olderResult.outcome() == APPLIED || olderResult.outcome() == STALE);
        assertInboxOutcome(older, olderResult.outcome());
        assertInboxOutcome(newer, APPLIED);
        assertEquals(newer.estimate(), storedEstimate());
    }

    private List<SupplierDeliveryEventProcessingResult> processConcurrently(
            SupplierDeliveryEvent first,
            SupplierDeliveryEvent second
    ) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var tasks = List.of(first, second).stream()
                    .map(event -> executor.submit(() -> {
                        ready.countDown();
                        assertTrue(start.await(10, TimeUnit.SECONDS));
                        return processor.process(event);
                    }))
                    .toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return List.of(tasks.getFirst().get(15, TimeUnit.SECONDS),
                    tasks.getLast().get(15, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));
        }
    }

    private void assertInboxOutcome(
            SupplierDeliveryEvent event,
            SupplierDeliveryWriteOutcome outcome
    ) {
        var entry = inboxRepository.findById(
                event.eventId()
        ).orElseThrow();

        assertEquals(event, entry.event());

        assertFalse(entry.isPending());

        assertEquals(
                outcome,
                entry.outcome().orElseThrow()
        );
    }

    private SupplierDeliveryEstimate storedEstimate() {

        return estimateRepository
                .findByPurchaseOrderAndSupplier(
                        orderId,
                        SUPPLIER_ID
                )
                .orElseThrow();
    }

    private SupplierDeliveryEvent event(
            long revision,
            LocalDate deliveryDate
    ) {
        return new SupplierDeliveryEvent(
                UUID.randomUUID(),
                new SupplierDeliveryEstimate(
                        orderId,
                        SUPPLIER_ID,
                        deliveryDate,
                        revision,
                        OCCURRED_AT.plusSeconds(revision)
                )
        );
    }
}
