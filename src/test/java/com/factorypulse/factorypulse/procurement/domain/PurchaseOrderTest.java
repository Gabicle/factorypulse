package com.factorypulse.factorypulse.procurement.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class PurchaseOrderTest {

    private static final PurchaseOrderId ORDER_ID =
            new PurchaseOrderId("PUR-1001");

    private static final SupplierId SUPPLIER_ID =
            new SupplierId("SUP-001");

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    private static final LocalDate DELIVERY_DATE =
            LocalDate.of(2027, 1, 15);

    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-08T10:00:00Z");

    private PurchaseOrder purchaseOrder(
            long orderedQuantity,
            long receivedQuantity,
            PurchaseOrderStatus status
    ) {
        return new PurchaseOrder(
                ORDER_ID,
                SUPPLIER_ID,
                COMPONENT_ID,
                orderedQuantity,
                receivedQuantity,
                DELIVERY_DATE,
                status,
                1L,
                UPDATED_AT
        );
    }

    @ParameterizedTest
    @CsvSource({
            "OPEN,                 0,   100, 100",
            "PARTIALLY_RECEIVED,   40,   60,  60",
            "RECEIVED,             100,   0,   0",
            "CANCELLED,            40,   60,   0",
            "CANCELLED,             0,  100,   0"
    })
    void shouldCalculateRemainingQuantities(
            PurchaseOrderStatus status,
            long received,
            long expectedOutstanding,
            long expectedRemaining
    ) {
        var order = purchaseOrder(100, received, status);

        assertEquals(expectedOutstanding, order.outstandingQuantity());
        assertEquals(expectedRemaining, order.expectedRemainingQuantity());
    }

    @ParameterizedTest
    @CsvSource({
            "OPEN,                 40",
            "OPEN,                100",
            "PARTIALLY_RECEIVED,    0",
            "PARTIALLY_RECEIVED,  100",
            "RECEIVED,              0",
            "RECEIVED,             40",
            "CANCELLED,           100"
    })
    void shouldRejectInconsistentStatus(
            PurchaseOrderStatus status,
            long received
    ) {
        assertThrows(IllegalArgumentException.class, () ->
                purchaseOrder(100, received, status)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveOrderedQuantity(long quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                purchaseOrder(quantity, 0, PurchaseOrderStatus.OPEN)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 101L})
    void shouldRejectInvalidReceivedQuantity(long quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                purchaseOrder(
                        100, quantity,
                        PurchaseOrderStatus.PARTIALLY_RECEIVED
                )
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSourceVersion(long version) {
        assertThrows(IllegalArgumentException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, SUPPLIER_ID, COMPONENT_ID,
                        100, 0, DELIVERY_DATE,
                        PurchaseOrderStatus.OPEN,
                        version, UPDATED_AT
                )
        );
    }

    @Test
    void shouldHandleMaximumOrderedQuantity() {
        var order = purchaseOrder(
                Long.MAX_VALUE,
                1L,
                PurchaseOrderStatus.PARTIALLY_RECEIVED
        );

        assertEquals(
                Long.MAX_VALUE - 1,
                order.expectedRemainingQuantity()
        );
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        null, SUPPLIER_ID, COMPONENT_ID,
                        100, 0, DELIVERY_DATE,
                        PurchaseOrderStatus.OPEN, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullSupplierId() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, null, COMPONENT_ID,
                        100, 0, DELIVERY_DATE,
                        PurchaseOrderStatus.OPEN, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullComponentId() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, SUPPLIER_ID, null,
                        100, 0, DELIVERY_DATE,
                        PurchaseOrderStatus.OPEN, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullExpectedDeliveryDate() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, SUPPLIER_ID, COMPONENT_ID,
                        100, 0, null,
                        PurchaseOrderStatus.OPEN, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, SUPPLIER_ID, COMPONENT_ID,
                        100, 0, DELIVERY_DATE,
                        null, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullSourceUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new PurchaseOrder(
                        ORDER_ID, SUPPLIER_ID, COMPONENT_ID,
                        100, 0, DELIVERY_DATE,
                        PurchaseOrderStatus.OPEN, 1L, null
                )
        );
    }
}