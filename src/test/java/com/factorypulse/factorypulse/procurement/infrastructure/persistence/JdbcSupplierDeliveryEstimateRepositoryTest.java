package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryEstimateRepository;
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

import static com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcSupplierDeliveryEstimateRepositoryTest {

    private static final PurchaseOrderId ORDER_ID =
            new PurchaseOrderId("PUR-9001");

    private static final SupplierId SUPPLIER_ID =
            new SupplierId("SUP-001");

    private static final LocalDate ORIGINAL_DATE =
            LocalDate.of(2027, 1, 15);

    private static final Instant OCCURRED_AT =
            Instant.parse("2026-12-13T10:00:00Z");

    @Autowired
    private SupplierDeliveryEstimateRepository repository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Test
    void shouldReturnEmptyWhenEstimateDoesNotExist() {
        assertTrue(
                repository.findByPurchaseOrderAndSupplier(
                        ORDER_ID, SUPPLIER_ID
                ).isEmpty()
        );
    }

    @Test
    void shouldPersistEstimateBeforePurchaseOrderArrives() {

        assertTrue(
                purchaseOrderRepository.findById(ORDER_ID).isEmpty()
        );

        var estimate = snapshot(1L, ORIGINAL_DATE);

        assertEquals(APPLIED, repository.applySnapshot(estimate));

        assertEquals(estimate, storedEstimate());
    }

    @Test
    void shouldApplyNewerSupplierRevision() {

        var original = snapshot(1L, ORIGINAL_DATE);
        var updated = snapshot(2L, ORIGINAL_DATE.plusDays(7));

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(APPLIED, repository.applySnapshot(updated));

        assertEquals(updated, storedEstimate());
    }

    @Test
    void shouldRejectStaleSupplierRevision() {

        var newer = snapshot(2L, ORIGINAL_DATE.plusDays(7));
        var older = snapshot(1L, ORIGINAL_DATE);

        assertEquals(APPLIED, repository.applySnapshot(newer));
        assertEquals(STALE, repository.applySnapshot(older));

        assertEquals(newer, storedEstimate());
    }

    @Test
    void shouldDetectDuplicateEstimate() {

        var estimate = snapshot(1L, ORIGINAL_DATE);

        assertEquals(APPLIED, repository.applySnapshot(estimate));
        assertEquals(DUPLICATE, repository.applySnapshot(estimate));

        assertEquals(estimate, storedEstimate());
    }

    @Test
    void shouldDetectConflictingEstimate() {

        var original = snapshot(1L, ORIGINAL_DATE);
        var conflicting = snapshot(1L, ORIGINAL_DATE.plusDays(7));

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(CONFLICT, repository.applySnapshot(conflicting));

        assertEquals(original, storedEstimate());
    }

    @Test
    void shouldMaintainIndependentSupplierRevisions() {

        var firstSupplier = snapshot(
                5L,
                ORIGINAL_DATE.plusDays(7)
        );

        var secondSupplierId = new SupplierId("SUP-004");

        var secondSupplier = new SupplierDeliveryEstimate(
                ORDER_ID,
                secondSupplierId,
                ORIGINAL_DATE.plusDays(2),
                1L,
                OCCURRED_AT
        );

        assertEquals(
                APPLIED,
                repository.applySnapshot(firstSupplier)
        );

        assertEquals(
                APPLIED,
                repository.applySnapshot(secondSupplier)
        );

        assertEquals(firstSupplier, storedEstimate());

        assertEquals(
                secondSupplier,
                repository.findByPurchaseOrderAndSupplier(
                        ORDER_ID, secondSupplierId
                ).orElseThrow()
        );
    }

    @Test
    void shouldMaintainIndependentPurchaseOrders() {

        var first = snapshot(2L, ORIGINAL_DATE);

        var secondOrderId = new PurchaseOrderId("PUR-9002");

        var second = new SupplierDeliveryEstimate(
                secondOrderId,
                SUPPLIER_ID,
                ORIGINAL_DATE.plusDays(3),
                1L,
                OCCURRED_AT
        );

        assertEquals(APPLIED, repository.applySnapshot(first));
        assertEquals(APPLIED, repository.applySnapshot(second));

        assertEquals(first, storedEstimate());

        assertEquals(
                second,
                repository.findByPurchaseOrderAndSupplier(
                        secondOrderId, SUPPLIER_ID
                ).orElseThrow()
        );
    }

    @Test
    void shouldNotOverwriteErpPurchaseOrder() {

        var purchaseOrder = new PurchaseOrder(
                ORDER_ID,
                SUPPLIER_ID,
                new ComponentId("BR-208"),
                500L,
                0L,
                ORIGINAL_DATE,
                PurchaseOrderStatus.OPEN,
                5L,
                OCCURRED_AT
        );

        purchaseOrderRepository.applySnapshot(purchaseOrder);

        var estimate = snapshot(
                2L,
                ORIGINAL_DATE.plusDays(7)
        );

        assertEquals(APPLIED, repository.applySnapshot(estimate));

        assertEquals(
                purchaseOrder,
                purchaseOrderRepository.findById(ORDER_ID)
                        .orElseThrow()
        );

        assertEquals(estimate, storedEstimate());
    }

    @Test
    void shouldRejectUnsupportedTimestampPrecision() {

        var estimate = new SupplierDeliveryEstimate(
                ORDER_ID,
                SUPPLIER_ID,
                ORIGINAL_DATE,
                1L,
                OCCURRED_AT.plusNanos(123)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.applySnapshot(estimate)
        );

        assertTrue(
                repository.findByPurchaseOrderAndSupplier(
                        ORDER_ID, SUPPLIER_ID
                ).isEmpty()
        );
    }

    @Test
    void shouldRejectNullArguments() {

        assertAll(
                () -> assertThrows(
                        NullPointerException.class,
                        () -> repository.applySnapshot(null)
                ),
                () -> assertThrows(
                        NullPointerException.class,
                        () -> repository.findByPurchaseOrderAndSupplier(
                                null, SUPPLIER_ID
                        )
                ),
                () -> assertThrows(
                        NullPointerException.class,
                        () -> repository.findByPurchaseOrderAndSupplier(
                                ORDER_ID, null
                        )
                )
        );
    }

    private SupplierDeliveryEstimate storedEstimate() {
        return repository.findByPurchaseOrderAndSupplier(
                ORDER_ID,
                SUPPLIER_ID
        ).orElseThrow();
    }

    private SupplierDeliveryEstimate snapshot(
            long revision,
            LocalDate deliveryDate
    ) {
        return new SupplierDeliveryEstimate(
                ORDER_ID,
                SUPPLIER_ID,
                deliveryDate,
                revision,
                OCCURRED_AT.plusSeconds(revision)
        );
    }
}