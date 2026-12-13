package com.factorypulse.factorypulse.procurement.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class SupplierDeliveryEstimateTest {

    private static final PurchaseOrderId ORDER_ID =
            new PurchaseOrderId("PUR-1001");

    private static final SupplierId SUPPLIER_ID =
            new SupplierId("SUP-001");

    private static final LocalDate DELIVERY_DATE =
            LocalDate.of(2027, 1, 22);

    private static final Instant OCCURRED_AT =
            Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void shouldAcceptValidDeliveryEstimate() {
        assertDoesNotThrow(() ->
                new SupplierDeliveryEstimate(
                        ORDER_ID,
                        SUPPLIER_ID,
                        DELIVERY_DATE,
                        2L,
                        OCCURRED_AT
                )
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSupplierRevision(long revision) {
        assertThrows(IllegalArgumentException.class, () ->
                new SupplierDeliveryEstimate(
                        ORDER_ID,
                        SUPPLIER_ID,
                        DELIVERY_DATE,
                        revision,
                        OCCURRED_AT
                )
        );
    }

    @Test
    void shouldRejectNullRequiredFields() {
        assertAll(
                () -> assertThrows(NullPointerException.class, () ->
                        new SupplierDeliveryEstimate(
                                null, SUPPLIER_ID,
                                DELIVERY_DATE, 1L, OCCURRED_AT
                        )
                ),
                () -> assertThrows(NullPointerException.class, () ->
                        new SupplierDeliveryEstimate(
                                ORDER_ID, null,
                                DELIVERY_DATE, 1L, OCCURRED_AT
                        )
                ),
                () -> assertThrows(NullPointerException.class, () ->
                        new SupplierDeliveryEstimate(
                                ORDER_ID, SUPPLIER_ID,
                                null, 1L, OCCURRED_AT
                        )
                ),
                () -> assertThrows(NullPointerException.class, () ->
                        new SupplierDeliveryEstimate(
                                ORDER_ID, SUPPLIER_ID,
                                DELIVERY_DATE, 1L, null
                        )
                )
        );
    }

    @Test
    void shouldAcceptAnOverdueDeliveryEstimate() {
        assertDoesNotThrow(() ->
                new SupplierDeliveryEstimate(
                        ORDER_ID,
                        SUPPLIER_ID,
                        LocalDate.of(2026, 12, 12),
                        1L,
                        OCCURRED_AT
                )
        );
    }
}