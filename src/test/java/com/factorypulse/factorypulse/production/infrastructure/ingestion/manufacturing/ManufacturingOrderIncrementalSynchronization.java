package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpoint;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;

import java.util.Objects;

public final class ManufacturingOrderIncrementalSynchronization {

    private final ManufacturingOrderHttpClient httpClient;
    private final ManufacturingOrderChangePageDecoder decoder;
    private final ManufacturingOrderChangePageProcessor processor;
    private final IngestionCheckpointRepository checkpointRepository;

    private final String sourceKey;
    private final int pageSize;

    public ManufacturingOrderIncrementalSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderChangePageDecoder decoder,
            ManufacturingOrderChangePageProcessor processor,
            IngestionCheckpointRepository checkpointRepository,
            String sourceKey,
            int pageSize
    ) {
        this.httpClient = Objects.requireNonNull(httpClient);
        this.decoder = Objects.requireNonNull(decoder);
        this.processor = Objects.requireNonNull(processor);
        this.checkpointRepository = Objects.requireNonNull(checkpointRepository);

        this.sourceKey = IngestionCheckpoint.normalizeSourceKey(sourceKey);

        if (pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100"
            );
        }

        this.pageSize = pageSize;
    }

    public ManufacturingOrderBatchResult synchronize() {

        var checkpoint = checkpointRepository.loadOrInitialize(sourceKey);

        long after = checkpoint.lastProcessedSequence();

        String payload = httpClient.fetchChanges(after, pageSize);

        var page = decoder.decode(payload, after, pageSize);

        if (page.isEmpty()) {
            return new ManufacturingOrderBatchResult(0, 0, 0, 0, 0);
        }

        var result = processor.process(sourceKey, page);

        boolean advanced = checkpointRepository.advance(
                sourceKey,
                after,
                page.nextSequence()
        );

        if (!advanced) {
            throw new IllegalStateException(
                    "Checkpoint changed during synchronization for source: "
                            + sourceKey
            );
        }

        return result;
    }
}