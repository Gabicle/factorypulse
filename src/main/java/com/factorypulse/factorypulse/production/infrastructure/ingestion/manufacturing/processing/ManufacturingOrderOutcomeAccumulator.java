package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;

final class ManufacturingOrderOutcomeAccumulator {

    private int applied;
    private int stale;
    private int duplicate;
    private int conflict;
    private int invalid;

    void accept(ManufacturingOrderIngestionResult result) {
        switch (result) {
            case ManufacturingOrderIngestionResult.Processed processed -> {
                switch (processed.outcome()) {
                    case APPLIED -> applied++;
                    case STALE -> stale++;
                    case DUPLICATE -> duplicate++;
                    case CONFLICT -> conflict++;
                }
            }

            case ManufacturingOrderIngestionResult.Invalid rejected -> invalid++;
        }
    }

    ManufacturingOrderBatchResult toBatchResult() {
        return new ManufacturingOrderBatchResult(
                applied,
                stale,
                duplicate,
                conflict,
                invalid
        );
    }
}