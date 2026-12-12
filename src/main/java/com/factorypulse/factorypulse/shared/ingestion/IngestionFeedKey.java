package com.factorypulse.factorypulse.shared.ingestion;

import java.util.Objects;

public record IngestionFeedKey(String value) {

    public IngestionFeedKey {
        value = Objects.requireNonNull(
                value,
                "Feed key must not be null"
        ).strip();

        if (value.isEmpty()) {
            throw new IllegalArgumentException(
                    "Feed key must not be blank"
            );
        }

        if (value.indexOf('\0') >= 0) {
            throw new IllegalArgumentException(
                    "Feed key must not contain NUL characters"
            );
        }
    }
}