package com.factorypulse.factorypulse.procurement.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record PurchaseOrder(
        PurchaseOrderId id,
        SupplierId supplierId,
        ComponentId componentId,
        long orderedQuantity,
        long receivedQuantity,
        LocalDate expectedDeliveryDate,
        PurchaseOrderStatus status,
        long sourceVersion,
        Instant sourceUpdatedAt
) {

    public PurchaseOrder {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(supplierId, "supplierId must not be null");
        Objects.requireNonNull(componentId, "componentId must not be null");
        Objects.requireNonNull(expectedDeliveryDate, "expectedDeliveryDate must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(sourceUpdatedAt, "sourceUpdatedAt must not be null");

        if (orderedQuantity <= 0) {
            throw new IllegalArgumentException(
                    "Ordered quantity must be positive"
            );
        }

        if (receivedQuantity < 0 || receivedQuantity > orderedQuantity) {
            throw new IllegalArgumentException(
                    "Received quantity must be between zero and ordered quantity"
            );
        }

        if (sourceVersion <= 0) {
            throw new IllegalArgumentException(
                    "Source version must be positive"
            );
        }

        boolean validStatus = switch (status) {
            case OPEN -> receivedQuantity == 0;
            case PARTIALLY_RECEIVED ->
                    receivedQuantity > 0 && receivedQuantity < orderedQuantity;
            case RECEIVED -> receivedQuantity == orderedQuantity;
            case CANCELLED -> receivedQuantity < orderedQuantity;
        };

        if (!validStatus) {
            throw new IllegalArgumentException(
                    "Purchase order status is inconsistent with received quantity"
            );
        }
    }

    public long outstandingQuantity() {
        return orderedQuantity - receivedQuantity;
    }

    public long expectedRemainingQuantity() {
        return switch (status) {
            case OPEN, PARTIALLY_RECEIVED -> outstandingQuantity();
            case RECEIVED, CANCELLED -> 0L;
        };
    }
}