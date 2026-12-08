package com.factorypulse.factorypulse.procurement.domain;

import com.factorypulse.factorypulse.shared.domain.IdentifierNormalizer;

public record SupplierId(String value) {

    public SupplierId {
        value = IdentifierNormalizer.normalize(value, "Supplier ID");
    }
}