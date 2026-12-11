package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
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
                        "full"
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
                        "incremental"
                );

        assertEquals(expected, synchronization.synchronize());

        verify(incremental).synchronize();

        verifyNoInteractions(httpClient, ingestion);
    }

    @Test
    void shouldRejectUnsupportedSynchronizationMode() {
        var exception = assertThrows(
                IllegalArgumentException.class,
                () -> configuration.manufacturingOrderSynchronization(
                        httpClient,
                        ingestion,
                        incremental,
                        "unsupported"
                )
        );

        assertTrue(
                exception.getMessage().contains(
                        "Unsupported manufacturing synchronization mode"
                )
        );

        verifyNoInteractions(httpClient, ingestion, incremental);
    }
}