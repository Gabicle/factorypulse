package com.factorypulse.factorypulse.shared.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class IngestionRejectionTest {

    private static final IngestionFeedKey FEED_KEY =
            new IngestionFeedKey("manufacturer-a");

    @Test
    void shouldCreateValidRejection() {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                "PO-1042",
                IngestionRejectionCategory.INVALID,
                "Invalid quantity"
        );

        assertEquals(FEED_KEY, rejection.feedKey());
        assertEquals(101L, rejection.sequence());
        assertEquals("PO-1042", rejection.sourceOrderId());
        assertEquals(
                IngestionRejectionCategory.INVALID,
                rejection.category()
        );
        assertEquals("Invalid quantity", rejection.reason());
    }

    @Test
    void shouldNormalizeTextFields() {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                "  PO-1042  ",
                IngestionRejectionCategory.INVALID,
                "  Invalid quantity  "
        );

        assertEquals(FEED_KEY, rejection.feedKey());
        assertEquals("PO-1042", rejection.sourceOrderId());
        assertEquals("Invalid quantity", rejection.reason());
    }

    @Test
    void shouldRejectNullFeedKey() {
        assertThrows(NullPointerException.class, () ->
                new IngestionRejection(
                        null,
                        101L,
                        "PO-1042",
                        IngestionRejectionCategory.INVALID,
                        "Invalid quantity"
                )
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSequence(long sequence) {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionRejection(
                        FEED_KEY,
                        sequence,
                        "PO-1042",
                        IngestionRejectionCategory.INVALID,
                        "Invalid quantity"
                )
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldNormalizeMissingOrderIdToNull(String orderId) {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                orderId,
                IngestionRejectionCategory.INVALID,
                "Missing order identifier"
        );

        assertNull(rejection.sourceOrderId());
    }

    @Test
    void shouldRejectNullCategory() {
        assertThrows(NullPointerException.class, () ->
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        "PO-1042",
                        null,
                        "Invalid quantity"
                )
        );
    }

    @Test
    void shouldRejectNullReason() {
        assertThrows(NullPointerException.class, () ->
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        "PO-1042",
                        IngestionRejectionCategory.INVALID,
                        null
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t"})
    void shouldRejectBlankReason(String reason) {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        "PO-1042",
                        IngestionRejectionCategory.INVALID,
                        reason
                )
        );
    }

    @Test
    void shouldAcceptConflictCategory() {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                "PO-1042",
                IngestionRejectionCategory.CONFLICT,
                "Same version with different content"
        );

        assertEquals(
                IngestionRejectionCategory.CONFLICT,
                rejection.category()
        );
    }

    @Test
    void shouldEscapeNulInSourceOrderId() {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                "PO-1042\0",
                IngestionRejectionCategory.INVALID,
                "Invalid order identifier"
        );

        assertEquals("PO-1042\\u0000", rejection.sourceOrderId());
    }

    @Test
    void shouldEscapeNulInRejectionReason() {
        var rejection = new IngestionRejection(
                FEED_KEY,
                101L,
                "PO-1042",
                IngestionRejectionCategory.INVALID,
                "Unexpected character: \0"
        );

        assertEquals(
                "Unexpected character: \\u0000",
                rejection.reason()
        );
    }
}