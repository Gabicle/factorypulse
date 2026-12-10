package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public final class ManufacturingOrderBatchProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(ManufacturingOrderBatchProcessor.class);

    private final ManufacturingOrderIngestionCoordinator coordinator;

    public ManufacturingOrderBatchProcessor(
            ManufacturingOrderIngestionCoordinator coordinator
    ) {
        this.coordinator = Objects.requireNonNull(coordinator);
    }

    public ManufacturingOrderBatchResult process(
            List<ManufacturingOrderDto> orders
    ) {
        Objects.requireNonNull(orders, "Orders must not be null");

        return processRecords(
                orders,
                coordinator::ingest,
                this::sourceOrderNumber
        );
    }

    public ManufacturingOrderBatchResult processDecoded(
            List<ManufacturingOrderDecodingResult> records
    ) {
        Objects.requireNonNull(records, "Records must not be null");

        return processRecords(
                records,
                this::ingestDecodedRecord,
                this::decodedSourceOrderNumber
        );
    }

    private ManufacturingOrderIngestionResult ingestDecodedRecord(
            ManufacturingOrderDecodingResult result
    ) {
        return switch (result) {
            case ManufacturingOrderDecodingResult.Decoded decoded ->
                    coordinator.ingest(decoded.order());

            case ManufacturingOrderDecodingResult.Invalid invalid ->
                    new ManufacturingOrderIngestionResult.Invalid(
                            invalid.sourceOrderNumber(),
                            "JSON decoding failed: " + invalid.reason()
                    );

            case null ->
                    new ManufacturingOrderIngestionResult.Invalid(
                            null,
                            "Decoding result must not be null"
                    );
        };
    }

    private <T> ManufacturingOrderBatchResult processRecords(
            List<T> records,
            Function<T, ManufacturingOrderIngestionResult> ingestion,
            Function<T, String> sourceIdentifier
    ) {
        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        int position = 0;

        for (T record : records) {
            position++;

            ManufacturingOrderIngestionResult result;

            try {
                result = ingestion.apply(record);
            } catch (RuntimeException exception) {
                log.error(
                        "Batch stopped at record {}/{}. Source order: {}",
                        position,
                        records.size(),
                        sourceIdentifier.apply(record),
                        exception
                );

                throw exception;
            }

            switch (result) {
                case ManufacturingOrderIngestionResult.Processed processed -> {
                    switch (processed.outcome()) {
                        case APPLIED -> applied++;
                        case STALE -> stale++;
                        case DUPLICATE -> duplicate++;
                        case CONFLICT -> {
                            conflict++;

                            log.warn(
                                    "Conflicting production order: {}",
                                    processed.orderId()
                            );
                        }
                    }
                }

                case ManufacturingOrderIngestionResult.Invalid rejected -> {
                    invalid++;

                    log.warn(
                            "Invalid manufacturing order: {}. Reason: {}",
                            rejected.sourceOrderNumber(),
                            rejected.reason()
                    );
                }
            }
        }

        return new ManufacturingOrderBatchResult(
                applied,
                stale,
                duplicate,
                conflict,
                invalid
        );
    }

    private String sourceOrderNumber(ManufacturingOrderDto order) {
        return order == null ? null : order.orderNumber();
    }

    private String decodedSourceOrderNumber(
            ManufacturingOrderDecodingResult result
    ) {
        return switch (result) {
            case ManufacturingOrderDecodingResult.Decoded decoded ->
                    sourceOrderNumber(decoded.order());

            case ManufacturingOrderDecodingResult.Invalid invalid ->
                    invalid.sourceOrderNumber();

            case null -> null;
        };
    }
}