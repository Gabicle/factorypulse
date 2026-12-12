package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDecodingResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.CONFLICT;

@Service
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
                result -> ManufacturingOrderRecordIngestion.ingest(
                        coordinator,
                        result
                ),
                this::decodedSourceOrderNumber
        );
    }

    private <T> ManufacturingOrderBatchResult processRecords(
            List<T> records,
            Function<T, ManufacturingOrderIngestionResult> ingestion,
            Function<T, String> sourceIdentifier
    ) {
        var accumulator = new ManufacturingOrderOutcomeAccumulator();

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

            accumulator.accept(result);
            logRejection(result);
        }

        return accumulator.toBatchResult();
    }

    private void logRejection(
            ManufacturingOrderIngestionResult result
    ) {
        switch (result) {
            case ManufacturingOrderIngestionResult.Processed processed -> {
                if (processed.outcome() == CONFLICT) {
                    log.warn(
                            "Conflicting production order: {}",
                            processed.orderId()
                    );
                }
            }

            case ManufacturingOrderIngestionResult.Invalid rejected -> log.warn(
                    "Invalid manufacturing order: {}. Reason: {}",
                    rejected.sourceOrderNumber(),
                    rejected.reason()
            );
        }
    }

    private String sourceOrderNumber(ManufacturingOrderDto order) {
        return order == null ? null : order.orderNumber();
    }

    private String decodedSourceOrderNumber(
            ManufacturingOrderDecodingResult result
    ) {
        return switch (result) {
            case ManufacturingOrderDecodingResult.Decoded decoded -> sourceOrderNumber(decoded.order());

            case ManufacturingOrderDecodingResult.Invalid invalid -> invalid.sourceOrderNumber();

            case null -> null;
        };
    }
}