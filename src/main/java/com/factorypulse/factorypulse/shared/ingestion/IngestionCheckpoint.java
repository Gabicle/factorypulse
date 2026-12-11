package com.factorypulse.factorypulse.shared.ingestion;

import java.time.Instant;
import java.util.Objects;

public record IngestionCheckpoint(
        IngestionFeedKey feedKey,
        long lastProcessedSequence,
        Instant updatedAt
) {
    public IngestionCheckpoint {
        Objects.requireNonNull(feedKey, "Feed key must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");

        if (lastProcessedSequence < 0) {
            throw new IllegalArgumentException(
                    "Checkpoint sequence cannot be negative"
            );
        }
    }
    
}