package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePageDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderChangePageProcessor;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;

import java.util.Objects;

import static com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingPagination.validatePageSize;

public final class ManufacturingOrderIncrementalSynchronization {

    private final ManufacturingOrderHttpClient httpClient;
    private final ManufacturingOrderChangePageDecoder decoder;
    private final ManufacturingOrderChangePageProcessor processor;
    private final IngestionCheckpointRepository checkpointRepository;

    private final IngestionFeedKey feedKey;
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
        this.feedKey = new IngestionFeedKey(sourceKey);

        validatePageSize(pageSize);

        this.pageSize = pageSize;
    }

    public ManufacturingOrderBatchResult synchronize() {

        var checkpoint = checkpointRepository.loadOrInitialize(feedKey);

        long after = checkpoint.lastProcessedSequence();

        String payload = httpClient.fetchChanges(after, pageSize);

        var page = decoder.decode(payload, after, pageSize);

        if (page.isEmpty()) {
            return new ManufacturingOrderBatchResult(0, 0, 0, 0, 0);
        }

        var result = processor.process(feedKey, page);

        boolean advanced = checkpointRepository.advance(
                feedKey,
                after,
                page.nextSequence()
        );

        if (!advanced) {
            throw new IllegalStateException(
                    "Checkpoint changed during synchronization for feed: "
                            + feedKey.value()
            );
        }

        return result;
    }
}