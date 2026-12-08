package com.factorypulse.factorypulse.quality.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class QualityInspectionIdTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidIdentifier(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new QualityInspectionId(value)
        );
    }

    @Test
    void shouldNormalizeIdentifier() {
        var id = new QualityInspectionId("  QI-1001  ");

        assertEquals("QI-1001", id.value());
    }

    @Test
    void shouldBeEqualWhenNormalizedValuesAreEqual() {
        var first = new QualityInspectionId("QI-1001");
        var second = new QualityInspectionId("  QI-1001  ");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldNotBeEqualWhenValuesAreDifferent() {
        assertNotEquals(
                new QualityInspectionId("QI-1001"),
                new QualityInspectionId("QI-1002")
        );
    }
}