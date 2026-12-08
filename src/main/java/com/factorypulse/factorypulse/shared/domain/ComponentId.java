package com.factorypulse.factorypulse.shared.domain;

public record ComponentId(String value) {

    public ComponentId {
        value = IdentifierNormalizer.normalize(
                value, "Component ID"
        );
    }
}