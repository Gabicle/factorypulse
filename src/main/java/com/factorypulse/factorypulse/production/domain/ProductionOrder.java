package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record ProductionOrder(
        ProductionOrderId id,
        ProductId productId,
        int quantity,
        LocalDate plannedStartDate,
        Priority priority,
        ProductionOrderStatus status,
        long sourceVersion,
        Instant sourceUpdatedAt
){
    public ProductionOrder {
        Objects.requireNonNull(id, "productionOrderId cannot be null");
        Objects.requireNonNull(productId, "productId must not be null");

        if (quantity <= 0){
            throw new IllegalArgumentException("Quantity must be positive");
        }

        if (sourceVersion <= 0){
            throw new IllegalArgumentException("Source version must be positive");
        }

        Objects.requireNonNull(plannedStartDate, "plannedStartDate must not be null");
        Objects.requireNonNull(priority, "priority must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(sourceUpdatedAt, "sourceUpdatedAt must not be null");
    }
}
