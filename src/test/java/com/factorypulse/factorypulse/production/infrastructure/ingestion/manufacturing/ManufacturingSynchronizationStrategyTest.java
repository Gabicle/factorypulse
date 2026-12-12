package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingProperties.SynchronizationMode.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ManufacturingSynchronizationStrategyTest {

    private final ManufacturingIngestionConfiguration configuration =
            new ManufacturingIngestionConfiguration();

    private final ManufacturingOrderHttpClient httpClient =
            mock(ManufacturingOrderHttpClient.class);

    private final ManufacturingOrderJsonIngestion ingestion =
            mock(ManufacturingOrderJsonIngestion.class);

    private final ManufacturingOrderIncrementalSynchronization incremental =
            mock(ManufacturingOrderIncrementalSynchronization.class);

    @Test
    void shouldSelectFullSynchronization() {
        String payload = "[]";

        var expected =
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 0);

        when(httpClient.fetchOrders()).thenReturn(payload);
        when(ingestion.ingest(payload)).thenReturn(expected);

        var synchronization =
                configuration.manufacturingOrderSynchronization(
                        httpClient,
                        ingestion,
                        incremental,
                        properties(FULL)
                );

        assertEquals(expected, synchronization.synchronize());

        verify(httpClient).fetchOrders();
        verify(ingestion).ingest(payload);

        verifyNoInteractions(incremental);
    }

    @Test
    void shouldSelectIncrementalSynchronization() {
        var expected =
                new ManufacturingOrderBatchResult(1, 0, 1, 0, 0);

        when(incremental.synchronize()).thenReturn(expected);

        var synchronization =
                configuration.manufacturingOrderSynchronization(
                        httpClient,
                        ingestion,
                        incremental,
                        properties(INCREMENTAL)
                );

        assertEquals(expected, synchronization.synchronize());

        verify(incremental).synchronize();

        verifyNoInteractions(httpClient, ingestion);
    }

    private ManufacturingProperties properties(
            ManufacturingProperties.SynchronizationMode mode
    ) {
        return new ManufacturingProperties(
                URI.create("http://127.0.0.1:8081"),
                2000,
                5000,
                new ManufacturingProperties.Synchronization(
                        mode,
                        "manufacturer-a",
                        50
                )
        );
    }
}