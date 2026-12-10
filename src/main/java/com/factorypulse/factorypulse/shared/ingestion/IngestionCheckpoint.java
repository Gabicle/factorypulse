package com.factorypulse.factorypulse.shared.ingestion;

import java.time.Instant;
import java.util.Objects;

public record IngestionCheckpoint(
        String sourceKey,
        long lastProcessedSequence,
        Instant updatedAt
) {

    public IngestionCheckpoint {
        sourceKey = normalizeSourceKey(sourceKey);

        if (lastProcessedSequence < 0) {
            throw new IllegalArgumentException(
                    "Checkpoint sequence cannot be negative"
            );
        }

        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public static String normalizeSourceKey(String sourceKey) {
        String normalized = Objects.requireNonNull(
                sourceKey,
                "Source key must not be null"
        ).strip();

        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(
                    "Source key must not be blank"
            );
        }

        return normalized;
    }
}