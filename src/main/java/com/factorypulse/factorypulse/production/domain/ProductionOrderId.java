package com.factorypulse.factorypulse.production.domain;

public record ProductionOrderId(String value) {

    public ProductionOrderId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Production order ID must not be null or blank"
            );
        }

        value = value.strip();
    }
}
