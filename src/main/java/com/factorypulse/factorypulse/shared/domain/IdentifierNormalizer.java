package com.factorypulse.factorypulse.shared.domain;

public final class IdentifierNormalizer {

    private IdentifierNormalizer() {
    }

    public static String normalize(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " must not be null or blank"
            );
        }

        return value.strip();
    }
}