package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import java.util.List;

public record ManufacturingOrderChangePage(
        long nextSequence,
        List<ManufacturingOrderChange> changes
) {
    public ManufacturingOrderChangePage {
        if (nextSequence < 0) {
            throw new IllegalArgumentException(
                    "Next sequence cannot be negative"
            );
        }

        changes = List.copyOf(changes);
    }

    public boolean isEmpty() {
        return changes.isEmpty();
    }
}