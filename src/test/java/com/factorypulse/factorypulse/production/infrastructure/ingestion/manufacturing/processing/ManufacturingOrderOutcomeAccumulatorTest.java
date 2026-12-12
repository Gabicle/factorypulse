package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import org.junit.jupiter.api.Test;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ManufacturingOrderOutcomeAccumulatorTest {

    private static final ProductionOrderId ORDER_ID =
            new ProductionOrderId("PO-1042");

    @Test
    void shouldAccumulateAllOutcomes() {
        var accumulator = new ManufacturingOrderOutcomeAccumulator();

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, APPLIED
                )
        );

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, APPLIED
                )
        );

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, STALE
                )
        );

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, DUPLICATE
                )
        );

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, CONFLICT
                )
        );

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Invalid(
                        "PO-1042",
                        "Invalid quantity"
                )
        );

        var result = accumulator.toBatchResult();

        assertEquals(
                new ManufacturingOrderBatchResult(2, 1, 1, 1, 1),
                result
        );

        assertEquals(6L, result.totalProcessed());
    }

    @Test
    void shouldProduceIndependentImmutableSnapshots() {
        var accumulator = new ManufacturingOrderOutcomeAccumulator();

        var initial = accumulator.toBatchResult();

        accumulator.accept(
                new ManufacturingOrderIngestionResult.Processed(
                        ORDER_ID, APPLIED
                )
        );

        var updated = accumulator.toBatchResult();

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                initial
        );

        assertEquals(
                new ManufacturingOrderBatchResult(1, 0, 0, 0, 0),
                updated
        );

        assertEquals(
                initial,
                new ManufacturingOrderOutcomeAccumulator().toBatchResult()
        );
    }
}