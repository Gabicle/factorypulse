package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ManufacturingOrderSynchronization {

    private final ManufacturingOrderHttpClient client;
    private final ManufacturingOrderJsonIngestion ingestion;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public ManufacturingOrderSynchronization(
            ManufacturingOrderHttpClient client,
            ManufacturingOrderJsonIngestion ingestion
    ) {
        this.client = Objects.requireNonNull(client);
        this.ingestion = Objects.requireNonNull(ingestion);
    }

    public ManufacturingOrderBatchResult synchronize() {

        if (!running.compareAndSet(false, true)) {
            throw new ManufacturingSynchronizationAlreadyInProgressException();
        }

        try {
            String payload = client.fetchOrders();

            return ingestion.ingest(payload);

        } finally {
            running.set(false);
        }
    }
}