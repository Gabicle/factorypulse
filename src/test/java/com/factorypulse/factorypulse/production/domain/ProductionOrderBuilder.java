package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.time.Instant;
import java.time.LocalDate;

final class ProductionOrderBuilder {

    private ProductionOrderId id = new ProductionOrderId("PO-1042");
    private ProductId productId = new ProductId("ENGINE-X100");
    private int quantity = 5;
    private LocalDate plannedStartDate = LocalDate.of(2027, 1, 15);
    private Priority priority = Priority.NORMAL;
    private ProductionOrderStatus status = ProductionOrderStatus.PLANNED;
    private long sourceVersion = 1L;
    private Instant sourceUpdatedAt =
            Instant.parse("2026-12-08T10:00:00Z");

    public ProductionOrderBuilder id(ProductionOrderId id) {
        this.id = id;
        return this;
    }

    public ProductionOrderBuilder productId(ProductId productId){
        this.productId = productId;
        return this;
    }

    public ProductionOrderBuilder quantity(int quantity) {
        this.quantity = quantity;
        return this;
    }

    public ProductionOrderBuilder sourceVersion(long sourceVersion){
        this.sourceVersion = sourceVersion;
        return this;
    }

    public ProductionOrderBuilder plannedStartDate(LocalDate plannedStartDate) {
        this.plannedStartDate = plannedStartDate;
        return this;
    }

    public ProductionOrderBuilder priority(Priority priority) {
        this.priority = priority;
        return this;
    }

    public ProductionOrderBuilder status(ProductionOrderStatus status) {
        this.status = status;
        return this;
    }

    public ProductionOrderBuilder sourceUpdatedAt(Instant sourceUpdatedAt) {
        this.sourceUpdatedAt = sourceUpdatedAt;
        return this;
    }

    public ProductionOrder build() {
        return new ProductionOrder(
                id,
                productId,
                quantity,
                plannedStartDate,
                priority,
                status,
                sourceVersion,
                sourceUpdatedAt
        );
    }
}