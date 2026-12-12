package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv;

import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding.InventoryCsvDecoder;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.processing.InventoryCsvMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public final class InventoryCsvIngestion {

    private static final Logger log =
            LoggerFactory.getLogger(InventoryCsvIngestion.class);

    private final InventoryCsvDecoder decoder;
    private final InventoryCsvMapper mapper;
    private final InventoryRepository repository;

    public InventoryCsvIngestion(
            InventoryCsvDecoder decoder,
            InventoryCsvMapper mapper,
            InventoryRepository repository
    ) {
        this.decoder = Objects.requireNonNull(decoder);
        this.mapper = Objects.requireNonNull(mapper);
        this.repository = Objects.requireNonNull(repository);
    }

    public InventoryBatchResult ingest(String payload) {
        var rows = decoder.decode(payload);

        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        for (var row : rows) {
            InventorySnapshot snapshot;

            try {
                snapshot = mapper.map(row);

            } catch (IllegalArgumentException exception) {
                invalid++;

                log.warn(
                        "Invalid inventory record {}: {}",
                        row.recordNumber(),
                        exception.getMessage()
                );

                continue;
            }

            var outcome = repository.applySnapshot(snapshot);

            switch (outcome) {
                case APPLIED -> applied++;
                case STALE -> stale++;
                case DUPLICATE -> duplicate++;

                case CONFLICT -> {
                    conflict++;

                    log.warn(
                            "Conflicting inventory snapshot: {}",
                            snapshot.componentId()
                    );
                }
            }
        }

        return new InventoryBatchResult(
                applied,
                stale,
                duplicate,
                conflict,
                invalid
        );
    }
}
