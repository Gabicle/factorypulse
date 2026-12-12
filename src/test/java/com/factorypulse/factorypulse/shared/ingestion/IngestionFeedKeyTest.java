package com.factorypulse.factorypulse.shared.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class IngestionFeedKeyTest {

    @Test
    void shouldNormalizeFeedKey() {
        var key = new IngestionFeedKey(
                "  manufacturer-a:production-orders  "
        );

        assertEquals("manufacturer-a:production-orders", key.value());
    }

    @Test
    void shouldPreserveExistingFeedKey() {
        var key = new IngestionFeedKey("manufacturer-a");

        assertEquals("manufacturer-a", key.value());
    }

    @Test
    void shouldCompareByNormalizedValue() {
        assertEquals(
                new IngestionFeedKey("manufacturer-a:inventory"),
                new IngestionFeedKey(" manufacturer-a:inventory ")
        );
    }

    @Test
    void shouldDistinguishIndependentFeeds() {
        assertNotEquals(
                new IngestionFeedKey("manufacturer-a:production-orders"),
                new IngestionFeedKey("manufacturer-a:inventory")
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void shouldRejectBlankFeedKey(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionFeedKey(value)
        );
    }

    @Test
    void shouldRejectNullFeedKey() {
        assertThrows(NullPointerException.class, () ->
                new IngestionFeedKey(null)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\0",
            "manufacturer-a\0",
            "manufacturer\0-a"
    })
    void shouldRejectFeedKeyContainingNul(String value) {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionFeedKey(value)
        );
    }
}