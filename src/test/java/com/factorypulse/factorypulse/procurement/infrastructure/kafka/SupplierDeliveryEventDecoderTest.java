package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SupplierDeliveryEventDecoderTest {

    private static final String VALID = """
            {
                "event_id": "7386cb16-bec5-4db4-b3f9-3c5a54aa784e",
                "event_type": "DELIVERY_DATE_UPDATED",
                "purchase_order_id": "PUR-1001",
                "supplier_id": "SUP-001",
                "supplier_revision": 5,
                "expected_delivery_date": "2027-01-22",
                "occurred_at": "2026-12-13T10:00:00.123456789Z"
            }
            """;

    private final SupplierDeliveryEventDecoder decoder = new SupplierDeliveryEventDecoder();

    @Test
    void shouldDecodeAndNormalizeTimestamp() {
        var event = decoder.decode("PUR-1001", VALID);
        assertEquals(5L, event.estimate().supplierRevision());
        assertEquals(Instant.parse("2026-12-13T10:00:00.123456Z"), event.estimate().occurredAt());
    }

    @Test
    void shouldRejectInvalidPayloads() {
        for (String invalid : new String[] {
                "", "{", "null", VALID + "{}", VALID.replace(": 5", ": 5.0"),
                VALID.replace(": 5", ": 9223372036854775808"),
                VALID.replace("2027-01-22", "2027-02-30"),
                VALID.replace("DELIVERY_DATE_UPDATED", "UNKNOWN"),
                VALID.replace("SUP-001", ""),
                VALID.replace("7386cb16-bec5-4db4-b3f9-3c5a54aa784e", "1-1-1-1-1")
        }) {
            assertThrows(IllegalArgumentException.class, () -> decoder.decode("PUR-1001", invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> decoder.decode("PUR-1001", null));
    }

    @Test
    void shouldRejectMismatchedKey() {
        assertThrows(IllegalArgumentException.class, () -> decoder.decode("PUR-1002", VALID));
    }
}
