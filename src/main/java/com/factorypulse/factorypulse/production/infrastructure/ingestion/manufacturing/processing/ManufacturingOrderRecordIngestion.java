package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDecodingResult;

final class ManufacturingOrderRecordIngestion {

    private ManufacturingOrderRecordIngestion() {
    }

    static ManufacturingOrderIngestionResult ingest(
            ManufacturingOrderIngestionCoordinator coordinator,
            ManufacturingOrderDecodingResult result
    ) {
        return switch (result) {
            case ManufacturingOrderDecodingResult.Decoded decoded -> coordinator.ingest(decoded.order());

            case ManufacturingOrderDecodingResult.Invalid invalid -> new ManufacturingOrderIngestionResult.Invalid(
                    invalid.sourceOrderNumber(),
                    "JSON decoding failed: " + invalid.reason()
            );

            case null -> new ManufacturingOrderIngestionResult.Invalid(
                    null,
                    "Decoding result must not be null"
            );
        };
    }
}