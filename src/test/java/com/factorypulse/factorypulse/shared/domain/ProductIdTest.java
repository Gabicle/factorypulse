package com.factorypulse.factorypulse.shared.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ProductIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new ProductId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new ProductId("  ENGINE-X100  ");

        assertEquals("ENGINE-X100", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new ProductId("ENGINE-X100");
        var second = new ProductId("  ENGINE-X100  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        var first = new ProductId("ENGINE-X100");
        var second = new ProductId("ENGINE-X200");

        assertNotEquals(first, second);
    }
}