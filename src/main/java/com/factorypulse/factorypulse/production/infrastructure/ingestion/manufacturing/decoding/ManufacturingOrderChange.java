package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import java.util.Objects;

public record ManufacturingOrderChange(
        long sequence,
        ManufacturingOrderDecodingResult result
) {
    public ManufacturingOrderChange {
        if (sequence <= 0) {
            throw new IllegalArgumentException(
                    "Change sequence must be positive"
            );
        }

        Objects.requireNonNull(result);
    }
}