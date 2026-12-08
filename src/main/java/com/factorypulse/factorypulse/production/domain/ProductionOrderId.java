package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.IdentifierNormalizer;

public record ProductionOrderId(String value) {

    public ProductionOrderId {
        value = IdentifierNormalizer.normalize(
                value, "Production order ID"
        );
    }
}