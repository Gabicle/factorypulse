package com.factorypulse.factorypulse.production.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ProductionOrderIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new ProductionOrderId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new ProductionOrderId("  PO-1042  ");

        assertEquals("PO-1042", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new ProductionOrderId("PO-1042");
        var second = new ProductionOrderId("  PO-1042  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        var first = new ProductionOrderId("PO-1042");
        var second = new ProductionOrderId("PO-1043");

        assertNotEquals(first, second);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\0", "PO-1042\0", "PO-10\0" + "42"})
    void shouldRejectIdentifierContainingNul(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new ProductionOrderId(value)
        );
    }
}