package com.factorypulse.factorypulse.shared.ingestion;

public interface IngestionCheckpointRepository {

    IngestionCheckpoint loadOrInitialize(String sourceKey);

    boolean advance(
            String sourceKey,
            long expectedSequence,
            long nextSequence
    );
}