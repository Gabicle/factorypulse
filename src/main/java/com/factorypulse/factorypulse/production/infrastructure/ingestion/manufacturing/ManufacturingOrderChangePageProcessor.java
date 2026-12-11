package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpoint;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejection;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionCategory;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;

import java.util.Objects;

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
            String sourceKey,
            ManufacturingOrderChangePage page
    ) {
        sourceKey = IngestionCheckpoint.normalizeSourceKey(sourceKey);
        Objects.requireNonNull(page, "Page must not be null");

        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        for (var change : page.changes()) {

            var result = ingest(change.result());

            switch (result) {
                case ManufacturingOrderIngestionResult.Processed processed -> {
                    switch (processed.outcome()) {
                        case APPLIED -> applied++;
                        case STALE -> stale++;
                        case DUPLICATE -> duplicate++;

                        case CONFLICT -> {
                            rejectionRepository.record(
                                    new IngestionRejection(
                                            sourceKey,
                                            change.sequence(),
                                            processed.orderId().value(),
                                            IngestionRejectionCategory.CONFLICT,
                                            "Same source version with different content"
                                    )
                            );

                            conflict++;
                        }
                    }
                }

                case ManufacturingOrderIngestionResult.Invalid rejected -> {
                    rejectionRepository.record(
                            new IngestionRejection(
                                    sourceKey,
                                    change.sequence(),
                                    rejected.sourceOrderNumber(),
                                    IngestionRejectionCategory.INVALID,
                                    rejected.reason()
                            )
                    );

                    invalid++;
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

    private ManufacturingOrderIngestionResult ingest(
            ManufacturingOrderDecodingResult result
    ) {
        return switch (result) {
            case ManufacturingOrderDecodingResult.Decoded decoded ->
                    coordinator.ingest(decoded.order());

            case ManufacturingOrderDecodingResult.Invalid invalid ->
                    new ManufacturingOrderIngestionResult.Invalid(
                            invalid.sourceOrderNumber(),
                            "JSON decoding failed: " + invalid.reason()
                    );
        };
    }
}