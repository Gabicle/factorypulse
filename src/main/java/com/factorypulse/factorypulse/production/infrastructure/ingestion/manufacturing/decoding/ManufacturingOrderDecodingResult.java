package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

public sealed interface ManufacturingOrderDecodingResult
        permits ManufacturingOrderDecodingResult.Decoded,
        ManufacturingOrderDecodingResult.Invalid {

    record Decoded(
            ManufacturingOrderDto order
    ) implements ManufacturingOrderDecodingResult {}

    record Invalid(
            String sourceOrderNumber,
            String reason
    ) implements ManufacturingOrderDecodingResult {}
}