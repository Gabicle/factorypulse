package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

public final class ManufacturingOrderSynchronization {

    private final Supplier<ManufacturingOrderBatchResult> synchronizationAction;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public ManufacturingOrderSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderJsonIngestion ingestion
    ) {
        Objects.requireNonNull(httpClient);
        Objects.requireNonNull(ingestion);

        this.synchronizationAction =
                () -> ingestion.ingest(httpClient.fetchOrders());
    }

    public ManufacturingOrderSynchronization(
            ManufacturingOrderIncrementalSynchronization incrementalSynchronization
    ) {
        Objects.requireNonNull(incrementalSynchronization);

        this.synchronizationAction =
                incrementalSynchronization::synchronize;
    }

    public ManufacturingOrderBatchResult synchronize() {
        if (!running.compareAndSet(false, true)) {
            throw new ManufacturingSynchronizationAlreadyInProgressException();
        }

        try {
            return synchronizationAction.get();
        } finally {
            running.set(false);
        }
    }
}