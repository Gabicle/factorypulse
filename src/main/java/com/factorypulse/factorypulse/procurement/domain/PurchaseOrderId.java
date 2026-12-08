package com.factorypulse.factorypulse.procurement.domain;

import com.factorypulse.factorypulse.shared.domain.IdentifierNormalizer;

public record PurchaseOrderId(String value) {

    public PurchaseOrderId {
        value = IdentifierNormalizer.normalize(value, "Purchase order ID");
    }
}