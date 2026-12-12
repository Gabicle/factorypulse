package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePage;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejection;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionCategory;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;
import org.springframework.stereotype.Service;

import java.util.Objects;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.CONFLICT;

@Service
public final class ManufacturingOrderChangePageProcessor {

    private final ManufacturingOrderIngestionCoordinator coordinator;
    private final IngestionRejectionRepository rejectionRepository;

    public ManufacturingOrderChangePageProcessor(
            ManufacturingOrderIngestionCoordinator coordinator,
            IngestionRejectionRepository rejectionRepository
    ) {
        this.coordinator = Objects.requireNonNull(coordinator);
        this.rejectionRepository = Objects.requireNonNull(rejectionRepository);
    }

    public ManufacturingOrderBatchResult process(
            IngestionFeedKey feedKey,
            ManufacturingOrderChangePage page
    ) {
        Objects.requireNonNull(feedKey, "Feed key must not be null");
        Objects.requireNonNull(page, "Page must not be null");

        var accumulator = new ManufacturingOrderOutcomeAccumulator();

        for (var change : page.changes()) {
            var result = ManufacturingOrderRecordIngestion.ingest(
                    coordinator,
                    change.result()
            );

            recordRejection(feedKey, change.sequence(), result);

            accumulator.accept(result);
        }

        return accumulator.toBatchResult();
    }

    private void recordRejection(
            IngestionFeedKey feedKey,
            long sequence,
            ManufacturingOrderIngestionResult result
    ) {
        switch (result) {
            case ManufacturingOrderIngestionResult.Processed processed -> {
                if (processed.outcome() == CONFLICT) {
                    rejectionRepository.record(
                            new IngestionRejection(
                                    feedKey,
                                    sequence,
                                    processed.orderId().value(),
                                    IngestionRejectionCategory.CONFLICT,
                                    "Same source version with different content"
                            )
                    );
                }
            }

            case ManufacturingOrderIngestionResult.Invalid rejected -> rejectionRepository.record(
                    new IngestionRejection(
                            feedKey,
                            sequence,
                            rejected.sourceOrderNumber(),
                            IngestionRejectionCategory.INVALID,
                            rejected.reason()
                    )
            );
        }
    }
}