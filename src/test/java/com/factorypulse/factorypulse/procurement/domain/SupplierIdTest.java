package com.factorypulse.factorypulse.procurement.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SupplierIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new SupplierId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new SupplierId("  SUP-001  ");

        assertEquals("SUP-001", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new SupplierId("SUP-001");
        var second = new SupplierId("  SUP-001  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        assertNotEquals(
                new SupplierId("SUP-001"),
                new SupplierId("SUP-002")
        );
    }
}