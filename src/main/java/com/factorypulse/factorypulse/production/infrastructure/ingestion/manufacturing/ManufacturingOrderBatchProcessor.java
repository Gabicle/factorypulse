package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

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

        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        int position = 0;

        for (var order : orders) {
            position++;

            ManufacturingOrderIngestionResult result;

            try {
                result = coordinator.ingest(order);
            } catch (RuntimeException exception) {
                log.error(
                        "Batch stopped at record {}/{}. Source order: {}",
                        position,
                        orders.size(),
                        order == null ? null : order.orderNumber(),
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
}