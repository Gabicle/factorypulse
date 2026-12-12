package com.factorypulse.factorypulse.shared.ingestion;

import java.util.Objects;

public record IngestionRejection(
        IngestionFeedKey feedKey,
        long sequence,
        String sourceOrderId,
        IngestionRejectionCategory category,
        String reason
) {
    public IngestionRejection {
        Objects.requireNonNull(feedKey, "Feed key must not be null");

        if (sequence <= 0) {
            throw new IllegalArgumentException(
                    "Sequence must be positive"
            );
        }

        if (sourceOrderId != null) {
            sourceOrderId = escapeNul(sourceOrderId.strip());

            if (sourceOrderId.isEmpty()) {
                sourceOrderId = null;
            }
        }

        Objects.requireNonNull(category, "Category must not be null");
        Objects.requireNonNull(reason, "Reason must not be null");

        reason = escapeNul(reason.strip());

        if (reason.isEmpty()) {
            throw new IllegalArgumentException(
                    "Reason must not be blank"
            );
        }
    }

    private static String escapeNul(String value) {
        return value.replace("\0", "\\u0000");
    }
}