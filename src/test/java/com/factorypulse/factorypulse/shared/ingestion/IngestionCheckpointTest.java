package com.factorypulse.factorypulse.shared.ingestion;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class IngestionCheckpointTest {

    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-10T10:00:00Z");

    private static final IngestionFeedKey FEED_KEY =
            new IngestionFeedKey("manufacturer-a");

    @Test
    void shouldAcceptZeroSequence() {
        var checkpoint = new IngestionCheckpoint(
                FEED_KEY,
                0L,
                UPDATED_AT
        );

        assertEquals(FEED_KEY, checkpoint.feedKey());
        assertEquals(0L, checkpoint.lastProcessedSequence());
        assertEquals(UPDATED_AT, checkpoint.updatedAt());
    }

    @Test
    void shouldRejectNegativeSequence() {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionCheckpoint(FEED_KEY, -1L, UPDATED_AT)
        );
    }

    @Test
    void shouldRejectNullFeedKey() {
        assertThrows(NullPointerException.class, () ->
                new IngestionCheckpoint(null, 0L, UPDATED_AT)
        );
    }

    @Test
    void shouldRejectNullUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new IngestionCheckpoint(FEED_KEY, 0L, null)
        );
    }
}