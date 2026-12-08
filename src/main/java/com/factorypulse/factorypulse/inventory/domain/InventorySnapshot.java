package com.factorypulse.factorypulse.inventory.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.time.Instant;
import java.util.Objects;

public record InventorySnapshot(
        ComponentId componentId,
        long onHandQuantity,
        long reservedQuantity,
        long rejectedQuantity,
        long sourceVersion,
        Instant sourceUpdatedAt
) {

    public InventorySnapshot {
        Objects.requireNonNull(componentId, "componentId must not be null");
        Objects.requireNonNull(sourceUpdatedAt, "sourceUpdatedAt must not be null");

        if (onHandQuantity < 0) {
            throw new IllegalArgumentException(
                    "On-hand quantity must not be negative"
            );
        }

        if (reservedQuantity < 0) {
            throw new IllegalArgumentException(
                    "Reserved quantity must not be negative"
            );
        }

        if (rejectedQuantity < 0) {
            throw new IllegalArgumentException(
                    "Rejected quantity must not be negative"
            );
        }

        if (reservedQuantity > onHandQuantity - rejectedQuantity) {
            throw new IllegalArgumentException(
                    "Reserved and rejected quantities must not exceed on-hand quantity"
            );
        }

        if (sourceVersion <= 0) {
            throw new IllegalArgumentException(
                    "Source version must be positive"
            );
        }
    }

    public long availableQuantity() {
        return onHandQuantity - reservedQuantity - rejectedQuantity;
    }
}