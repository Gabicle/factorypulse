package com.factorypulse.factorypulse.shared.ingestion;

import java.util.Objects;

public record IngestionRejection(
        String sourceKey,
        long sequence,
        String sourceOrderId,
        IngestionRejectionCategory category,
        String reason
) {

    public IngestionRejection {
        sourceKey = IngestionCheckpoint.normalizeSourceKey(sourceKey);

        if (sequence <= 0) {
            throw new IllegalArgumentException(
                    "Sequence must be positive"
            );
        }

        if (sourceOrderId != null) {
            sourceOrderId = sourceOrderId.strip();

            if (sourceOrderId.isEmpty()) {
                sourceOrderId = null;
            }
        }

        Objects.requireNonNull(category, "Category must not be null");

        Objects.requireNonNull(reason, "Reason must not be null");

        reason = reason.strip();

        if (reason.isEmpty()) {
            throw new IllegalArgumentException(
                    "Reason must not be blank"
            );
        }
    }
}