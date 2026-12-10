package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.web.client.ResourceAccessException;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingOrderSynchronizationTest {

    private static final String PAYLOAD = "[]";

    private static final ManufacturingOrderBatchResult RESULT =
            new ManufacturingOrderBatchResult(0, 0, 0, 0, 0);

    private ManufacturingOrderHttpClient client;
    private ManufacturingOrderJsonIngestion ingestion;
    private ManufacturingOrderSynchronization synchronization;

    @BeforeEach
    void setUp() {
        client = mock(ManufacturingOrderHttpClient.class);
        ingestion = mock(ManufacturingOrderJsonIngestion.class);

        synchronization = new ManufacturingOrderSynchronization(
                client,
                ingestion
        );
    }

    @Test
    void shouldAllowSequentialSynchronizations() {
        when(client.fetchOrders()).thenReturn(PAYLOAD);
        when(ingestion.ingest(PAYLOAD)).thenReturn(RESULT);

        assertEquals(RESULT, synchronization.synchronize());
        assertEquals(RESULT, synchronization.synchronize());

        verify(client, times(2)).fetchOrders();
        verify(ingestion, times(2)).ingest(PAYLOAD);
    }

    @Test
    @Timeout(15)
    void shouldRejectOverlappingSynchronizations() throws Exception {

        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);

        when(client.fetchOrders()).thenAnswer(invocation -> {
            entered.countDown();

            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError(
                        "Timed out waiting to release synchronization"
                );
            }

            return PAYLOAD;
        });

        when(ingestion.ingest(PAYLOAD)).thenReturn(RESULT);

        try (var executor = Executors.newSingleThreadExecutor()) {

            var firstRun = executor.submit(
                    synchronization::synchronize
            );

            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));

                assertThrows(
                        ManufacturingSynchronizationAlreadyInProgressException.class,
                        synchronization::synchronize
                );

                assertThrows(
                        ManufacturingSynchronizationAlreadyInProgressException.class,
                        synchronization::synchronize
                );

                verify(client, times(1)).fetchOrders();
                verifyNoInteractions(ingestion);

            } finally {
                release.countDown();
            }

            assertEquals(
                    RESULT,
                    firstRun.get(5, TimeUnit.SECONDS)
            );
        }

        assertEquals(RESULT, synchronization.synchronize());

        verify(client, times(2)).fetchOrders();
        verify(ingestion, times(2)).ingest(PAYLOAD);
    }

    @Test
    void shouldReleaseGuardAfterHttpFailure() {

        var failure = new ResourceAccessException(
                "External API unavailable"
        );

        when(client.fetchOrders())
                .thenThrow(failure)
                .thenReturn(PAYLOAD);

        when(ingestion.ingest(PAYLOAD)).thenReturn(RESULT);

        var thrown = assertThrows(
                ResourceAccessException.class,
                synchronization::synchronize
        );

        assertSame(failure, thrown);

        verifyNoInteractions(ingestion);

        assertEquals(RESULT, synchronization.synchronize());

        verify(client, times(2)).fetchOrders();
        verify(ingestion, times(1)).ingest(PAYLOAD);
    }

    @Test
    void shouldReleaseGuardAfterIngestionFailure() {

        var failure = new DataAccessResourceFailureException(
                "Database unavailable"
        );

        when(client.fetchOrders()).thenReturn(PAYLOAD);

        when(ingestion.ingest(PAYLOAD))
                .thenThrow(failure)
                .thenReturn(RESULT);

        var thrown = assertThrows(
                DataAccessResourceFailureException.class,
                synchronization::synchronize
        );

        assertSame(failure, thrown);

        assertEquals(RESULT, synchronization.synchronize());

        verify(client, times(2)).fetchOrders();
        verify(ingestion, times(2)).ingest(PAYLOAD);
    }
}