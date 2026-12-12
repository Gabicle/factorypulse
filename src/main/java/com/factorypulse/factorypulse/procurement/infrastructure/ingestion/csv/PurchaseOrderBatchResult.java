package com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv;

public record PurchaseOrderBatchResult(
        int applied,
        int stale,
        int duplicate,
        int conflict,
        int invalid
) {

    public PurchaseOrderBatchResult {
        if (applied < 0 || stale < 0 || duplicate < 0
                || conflict < 0 || invalid < 0) {

            throw new IllegalArgumentException(
                    "Batch result counts cannot be negative"
            );
        }
    }

    public long totalProcessed() {
        return (long) applied
                + stale
                + duplicate
                + conflict
                + invalid;
    }
}