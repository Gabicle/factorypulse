package com.factorypulse.factorypulse.shared.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class IngestionRejectionTest {

    @Test
    void shouldCreateValidRejection() {
        var rejection = new IngestionRejection(
                "manufacturer-a",
                101L,
                "PO-1042",
                IngestionRejectionCategory.INVALID,
                "Invalid quantity"
        );

        assertEquals("manufacturer-a", rejection.sourceKey());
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
                "  manufacturer-a  ",
                101L,
                "  PO-1042  ",
                IngestionRejectionCategory.INVALID,
                "  Invalid quantity  "
        );

        assertEquals("manufacturer-a", rejection.sourceKey());
        assertEquals("PO-1042", rejection.sourceOrderId());
        assertEquals("Invalid quantity", rejection.reason());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidSourceKey(String sourceKey) {
        assertThrows(RuntimeException.class, () ->
                new IngestionRejection(
                        sourceKey,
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
                        "manufacturer-a",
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
                "manufacturer-a",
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
                        "manufacturer-a",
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
                        "manufacturer-a",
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
                        "manufacturer-a",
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
                "manufacturer-a",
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
}