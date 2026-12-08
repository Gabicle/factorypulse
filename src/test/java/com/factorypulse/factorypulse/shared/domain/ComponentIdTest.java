package com.factorypulse.factorypulse.shared.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ComponentIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new ComponentId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new ComponentId("  BR-208  ");

        assertEquals("BR-208", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new ComponentId("BR-208");
        var second = new ComponentId("  BR-208  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        var first = new ComponentId("BR-208");
        var second = new ComponentId("TB-104");

        assertNotEquals(first, second);
    }
}