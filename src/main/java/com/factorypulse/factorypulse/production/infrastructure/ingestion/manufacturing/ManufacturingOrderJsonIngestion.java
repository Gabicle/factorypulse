package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderJsonDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderBatchProcessor;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public final class ManufacturingOrderJsonIngestion {

    private final ManufacturingOrderJsonDecoder decoder;
    private final ManufacturingOrderBatchProcessor processor;

    public ManufacturingOrderJsonIngestion(
            ManufacturingOrderJsonDecoder decoder,
            ManufacturingOrderBatchProcessor processor
    ) {
        this.decoder = Objects.requireNonNull(decoder);
        this.processor = Objects.requireNonNull(processor);
    }

    public ManufacturingOrderBatchResult ingest(String payload) {
        var records = decoder.decode(payload);

        return processor.processDecoded(records);
    }
}