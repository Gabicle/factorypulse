package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.util.Objects;

public record BomLine(ComponentId componentId,
                      int quantityPerProduct) {

    public BomLine {
        Objects.requireNonNull(componentId, "componentId must not be null");

        if (quantityPerProduct <= 0) {
            throw new IllegalArgumentException(
                    "Quantity per product must be positive"
            );
        }
    }

    public long requiredQuantity(int productionQuantity) {
        if (productionQuantity <= 0) {
            throw new IllegalArgumentException(
                    "Production quantity must be positive"
            );
        }

        return (long) quantityPerProduct * productionQuantity;
    }
}
