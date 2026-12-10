package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import java.util.Objects;

public final class ManufacturingOrderSynchronization {

    private final ManufacturingOrderHttpClient client;
    private final ManufacturingOrderJsonIngestion ingestion;

    public ManufacturingOrderSynchronization(
            ManufacturingOrderHttpClient client,
            ManufacturingOrderJsonIngestion ingestion
    ) {
        this.client = Objects.requireNonNull(client);
        this.ingestion = Objects.requireNonNull(ingestion);
    }

    public ManufacturingOrderBatchResult synchronize() {
        String payload = client.fetchOrders();

        return ingestion.ingest(payload);
    }
}