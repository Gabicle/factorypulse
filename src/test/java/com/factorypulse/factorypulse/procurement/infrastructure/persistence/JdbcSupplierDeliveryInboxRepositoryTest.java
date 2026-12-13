package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome;
import com.factorypulse.factorypulse.procurement.domain.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcSupplierDeliveryInboxRepositoryTest {

    private static final UUID EVENT_ID =
            UUID.fromString(
                    "8e90ed46-216e-45bd-a9e1-e482253fd21c"
            );

    private static final LocalDate DELIVERY_DATE =
            LocalDate.of(2027, 1, 22);

    private static final Instant OCCURRED_AT =
            Instant.parse("2026-12-13T10:00:00Z");

    @Autowired
    private SupplierDeliveryInboxRepository repository;

    @Test
    void shouldReturnEmptyWhenEventDoesNotExist() {
        assertTrue(repository.findById(EVENT_ID).isEmpty());
    }

    @Test
    void shouldRegisterPendingEvent() {

        var event = event(DELIVERY_DATE);

        assertTrue(repository.registerIfAbsent(event));

        var stored = repository.findById(EVENT_ID)
                .orElseThrow();

        assertEquals(event, stored.event());
        assertTrue(stored.isPending());
        assertTrue(stored.outcome().isEmpty());
        assertNotNull(stored.recordedAt());
    }

    @Test
    void shouldRejectDuplicateEventRegistration() {

        var event = event(DELIVERY_DATE);

        assertTrue(repository.registerIfAbsent(event));
        assertFalse(repository.registerIfAbsent(event));

        assertEquals(
                event,
                repository.findById(EVENT_ID)
                        .orElseThrow()
                        .event()
        );
    }

    @Test
    void shouldPreserveOriginalEventWhenIdentityIsReused() {

        var original = event(DELIVERY_DATE);

        var conflicting = event(
                DELIVERY_DATE.plusDays(5)
        );

        assertTrue(repository.registerIfAbsent(original));
        assertFalse(repository.registerIfAbsent(conflicting));

        assertEquals(
                original,
                repository.findById(EVENT_ID)
                        .orElseThrow()
                        .event()
        );
    }

    @ParameterizedTest
    @EnumSource(SupplierDeliveryWriteOutcome.class)
    void shouldRecordFinalProcessingOutcome(
            SupplierDeliveryWriteOutcome outcome
    ) {

        repository.registerIfAbsent(event(DELIVERY_DATE));
        repository.markProcessed(EVENT_ID, outcome);

        var stored = repository.findById(EVENT_ID)
                .orElseThrow();

        assertFalse(stored.isPending());
        assertEquals(outcome, stored.outcome().orElseThrow());
    }

    @Test
    void shouldNotOverwriteCompletedOutcome() {

        repository.registerIfAbsent(event(DELIVERY_DATE));
        repository.markProcessed(EVENT_ID, APPLIED);

        assertThrows(
                IllegalStateException.class,
                () -> repository.markProcessed(EVENT_ID, CONFLICT)
        );

        assertEquals(
                APPLIED,
                repository.findById(EVENT_ID)
                        .orElseThrow()
                        .outcome()
                        .orElseThrow()
        );
    }

    @Test
    void shouldRejectCompletionOfUnknownEvent() {

        assertThrows(
                IllegalStateException.class,
                () -> repository.markProcessed(EVENT_ID, APPLIED)
        );
    }

    @Test
    void shouldRejectUnsupportedTimestampPrecision() {

        var event = new SupplierDeliveryEvent(
                EVENT_ID,
                new SupplierDeliveryEstimate(
                        new PurchaseOrderId("PUR-1001"),
                        new SupplierId("SUP-001"),
                        DELIVERY_DATE,
                        2L,
                        OCCURRED_AT.plusNanos(123)
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.registerIfAbsent(event)
        );

        assertTrue(repository.findById(EVENT_ID).isEmpty());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldRequireExistingTransactionForWrites() {

        assertThrows(
                IllegalTransactionStateException.class,
                () -> repository.registerIfAbsent(
                        event(DELIVERY_DATE)
                )
        );

        assertThrows(
                IllegalTransactionStateException.class,
                () -> repository.markProcessed(EVENT_ID, APPLIED)
        );

        assertTrue(repository.findById(EVENT_ID).isEmpty());
    }

    private SupplierDeliveryEvent event(LocalDate deliveryDate) {

        return new SupplierDeliveryEvent(
                EVENT_ID,
                new SupplierDeliveryEstimate(
                        new PurchaseOrderId("PUR-1001"),
                        new SupplierId("SUP-001"),
                        deliveryDate,
                        2L,
                        OCCURRED_AT
                )
        );
    }
}