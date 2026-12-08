package com.factorypulse.factorypulse.shared.domain;

public record ProductId(String value) {

    public ProductId {
        value = IdentifierNormalizer.normalize(value, "Product ID");
    }
}