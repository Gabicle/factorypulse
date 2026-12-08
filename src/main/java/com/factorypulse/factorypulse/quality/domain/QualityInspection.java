package com.factorypulse.factorypulse.quality.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.time.Instant;
import java.util.Objects;

public record QualityInspection(
        QualityInspectionId id,
        ComponentId componentId,
        long inspectedQuantity,
        long rejectedQuantity,
        Instant inspectedAt,
        long sourceVersion,
        Instant sourceUpdatedAt
) {

    public QualityInspection {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(componentId, "componentId must not be null");
        Objects.requireNonNull(inspectedAt, "inspectedAt must not be null");
        Objects.requireNonNull(sourceUpdatedAt, "sourceUpdatedAt must not be null");

        if (inspectedQuantity <= 0) {
            throw new IllegalArgumentException(
                    "Inspected quantity must be positive"
            );
        }

        if (rejectedQuantity < 0 || rejectedQuantity > inspectedQuantity) {
            throw new IllegalArgumentException(
                    "Rejected quantity must be between zero and inspected quantity"
            );
        }

        if (sourceVersion <= 0) {
            throw new IllegalArgumentException(
                    "Source version must be positive"
            );
        }

        if (sourceUpdatedAt.isBefore(inspectedAt)) {
            throw new IllegalArgumentException(
                    "Source update time cannot precede inspection time"
            );
        }
    }

    public long acceptedQuantity() {
        return inspectedQuantity - rejectedQuantity;
    }

    public boolean hasRejections() {
        return rejectedQuantity > 0;
    }
}