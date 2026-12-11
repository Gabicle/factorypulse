package com.factorypulse.factorypulse.shared.ingestion;

public interface IngestionCheckpointRepository {

    IngestionCheckpoint loadOrInitialize(IngestionFeedKey feedKey);

    boolean advance(
            IngestionFeedKey feedKey,
            long expectedSequence,
            long nextSequence
    );
}