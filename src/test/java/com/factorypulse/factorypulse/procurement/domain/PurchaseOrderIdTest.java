package com.factorypulse.factorypulse.procurement.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class PurchaseOrderIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new PurchaseOrderId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new PurchaseOrderId("  PUR-1001  ");

        assertEquals("PUR-1001", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new PurchaseOrderId("PUR-1001");
        var second = new PurchaseOrderId("  PUR-1001  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        assertNotEquals(
                new PurchaseOrderId("PUR-1001"),
                new PurchaseOrderId("PUR-1002")
        );
    }
}