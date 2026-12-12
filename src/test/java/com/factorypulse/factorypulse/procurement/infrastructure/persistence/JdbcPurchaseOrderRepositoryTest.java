package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.domain.*;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcPurchaseOrderRepositoryTest {

    private static final PurchaseOrderId ORDER_ID =
            new PurchaseOrderId("PUR-1001");

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    @Autowired
    private PurchaseOrderRepository repository;

    @Test
    void shouldReturnEmptyForUnknownOrder() {
        assertTrue(repository.findById(ORDER_ID).isEmpty());
    }

    @Test
    void shouldInsertAndRetrievePurchaseOrder() {
        var order = snapshot(1L, 500L);

        assertEquals(APPLIED, repository.applySnapshot(order));
        assertEquals(
                order,
                repository.findById(ORDER_ID).orElseThrow()
        );
    }

    @Test
    void shouldUpdateNewerVersion() {
        var original = snapshot(1L, 500L);
        var updated = snapshot(2L, 800L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(APPLIED, repository.applySnapshot(updated));

        assertEquals(
                updated,
                repository.findById(ORDER_ID).orElseThrow()
        );
    }

    @Test
    void shouldRejectStaleSnapshot() {
        var newer = snapshot(2L, 800L);

        assertEquals(APPLIED, repository.applySnapshot(newer));
        assertEquals(STALE, repository.applySnapshot(snapshot(1L, 500L)));

        assertEquals(
                newer,
                repository.findById(ORDER_ID).orElseThrow()
        );
    }

    @Test
    void shouldDetectDuplicateSnapshot() {
        var order = snapshot(1L, 500L);

        assertEquals(APPLIED, repository.applySnapshot(order));
        assertEquals(DUPLICATE, repository.applySnapshot(order));
    }

    @Test
    void shouldDetectConflictingSnapshot() {
        var original = snapshot(1L, 500L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(
                CONFLICT,
                repository.applySnapshot(snapshot(1L, 800L))
        );

        assertEquals(
                original,
                repository.findById(ORDER_ID).orElseThrow()
        );
    }

    @Test
    void shouldFindPurchaseOrdersByComponentInDeliveryOrder() {
        var first = snapshot(1L, 500L);

        var second = new PurchaseOrder(
                new PurchaseOrderId("PUR-1002"),
                new SupplierId("SUP-001"),
                COMPONENT_ID,
                200L,
                50L,
                LocalDate.of(2027, 1, 10),
                PurchaseOrderStatus.PARTIALLY_RECEIVED,
                1L,
                Instant.parse("2026-12-12T10:00:00Z")
        );

        repository.applySnapshot(first);
        repository.applySnapshot(second);

        assertEquals(
                List.of(second, first),
                repository.findByComponentId(COMPONENT_ID)
        );

        assertEquals(150L, second.expectedRemainingQuantity());
    }

    @Test
    void shouldReturnEmptyListForUnknownComponent() {
        assertTrue(repository.findByComponentId(
                new ComponentId("UNKNOWN-COMPONENT")
        ).isEmpty());
    }

    @Test
    void shouldRejectUnsupportedTimestampPrecision() {
        var order = new PurchaseOrder(
                ORDER_ID,
                new SupplierId("SUP-001"),
                COMPONENT_ID,
                500L,
                0L,
                LocalDate.of(2027, 1, 15),
                PurchaseOrderStatus.OPEN,
                1L,
                Instant.parse("2026-12-12T10:00:00.123456789Z")
        );

        assertThrows(IllegalArgumentException.class,
                () -> repository.applySnapshot(order));

        assertTrue(repository.findById(ORDER_ID).isEmpty());
    }

    private PurchaseOrder snapshot(long version, long orderedQuantity) {
        return new PurchaseOrder(
                ORDER_ID,
                new SupplierId("SUP-001"),
                COMPONENT_ID,
                orderedQuantity,
                0L,
                LocalDate.of(2027, 1, 15),
                PurchaseOrderStatus.OPEN,
                version,
                Instant.parse("2026-12-12T10:00:00Z")
                        .plusSeconds(version)
        );
    }
}