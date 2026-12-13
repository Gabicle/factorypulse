package com.factorypulse.factorypulse.procurement.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SupplierDeliveryEventTest {

    private static final UUID EVENT_ID =
            UUID.fromString(
                    "8e90ed46-216e-45bd-a9e1-e482253fd21c"
            );

    private static final SupplierDeliveryEstimate ESTIMATE =
            new SupplierDeliveryEstimate(
                    new PurchaseOrderId("PUR-1001"),
                    new SupplierId("SUP-001"),
                    LocalDate.of(2027, 1, 22),
                    2L,
                    Instant.parse("2026-12-13T10:00:00Z")
            );

    @Test
    void shouldAcceptValidEvent() {
        var event = new SupplierDeliveryEvent(
                EVENT_ID,
                ESTIMATE
        );

        assertEquals(EVENT_ID, event.eventId());
        assertEquals(ESTIMATE, event.estimate());
    }

    @Test
    void shouldRejectMissingEventId() {
        assertThrows(NullPointerException.class, () ->
                new SupplierDeliveryEvent(null, ESTIMATE)
        );
    }

    @Test
    void shouldRejectMissingEstimate() {
        assertThrows(NullPointerException.class, () ->
                new SupplierDeliveryEvent(EVENT_ID, null)
        );
    }
}