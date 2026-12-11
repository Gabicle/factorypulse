package com.factorypulse.factorypulse.shared.ingestion;

public interface IngestionRejectionRepository {

    /**
     * Records a rejection if the source and sequence
     * have not previously been recorded.
     *
     * Existing rejections remain unchanged.
     */
    void record(IngestionRejection rejection);
}