package com.factorypulse.factorypulse.shared.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class IngestionCheckpointTest {

    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void shouldNormalizeSourceKeyAndAcceptZeroSequence() {
        var checkpoint = new IngestionCheckpoint(
                "  Manufacturing  ",
                0L,
                UPDATED_AT
        );

        assertEquals("Manufacturing", checkpoint.sourceKey());
        assertEquals(0L, checkpoint.lastProcessedSequence());
        assertEquals(UPDATED_AT, checkpoint.updatedAt());
    }

    @Test
    void shouldRejectNegativeSequence() {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionCheckpoint(
                        "manufacturing",
                        -1L,
                        UPDATED_AT
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void shouldRejectBlankSourceKey(String sourceKey) {
        assertThrows(IllegalArgumentException.class, () ->
                new IngestionCheckpoint(
                        sourceKey,
                        0L,
                        UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullSourceKey() {
        assertThrows(NullPointerException.class, () ->
                new IngestionCheckpoint(null, 0L, UPDATED_AT)
        );
    }

    @Test
    void shouldRejectNullUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new IngestionCheckpoint("manufacturing", 0L, null)
        );
    }
}