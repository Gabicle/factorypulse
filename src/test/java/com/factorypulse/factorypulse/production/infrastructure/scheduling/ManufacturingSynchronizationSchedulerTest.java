package com.factorypulse.factorypulse.production.infrastructure.scheduling;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingSynchronizationAlreadyInProgressException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingSynchronizationSchedulerTest {

    private static final ManufacturingOrderBatchResult RESULT =
            new ManufacturingOrderBatchResult(2, 0, 0, 0, 0);

    private ManufacturingOrderSynchronization synchronization;
    private ManufacturingSynchronizationScheduler scheduler;

    @BeforeEach
    void setUp() {
        synchronization = mock(
                ManufacturingOrderSynchronization.class
        );

        scheduler = new ManufacturingSynchronizationScheduler(
                synchronization
        );
    }

    @Test
    void shouldExecuteSynchronization() {
        when(synchronization.synchronize())
                .thenReturn(RESULT);

        assertDoesNotThrow(scheduler::runSynchronization);

        verify(synchronization).synchronize();
    }

    @Test
    void shouldSkipWhenSynchronizationIsAlreadyRunning() {
        when(synchronization.synchronize())
                .thenThrow(
                        new ManufacturingSynchronizationAlreadyInProgressException()
                )
                .thenReturn(RESULT);

        assertDoesNotThrow(scheduler::runSynchronization);
        assertDoesNotThrow(scheduler::runSynchronization);

        verify(synchronization, times(2)).synchronize();
    }

    @Test
    void shouldAllowFutureExecutionAfterFailure() {
        when(synchronization.synchronize())
                .thenThrow(
                        new ResourceAccessException(
                                "External API unavailable"
                        )
                )
                .thenReturn(RESULT);

        assertDoesNotThrow(scheduler::runSynchronization);
        assertDoesNotThrow(scheduler::runSynchronization);

        verify(synchronization, times(2)).synchronize();
    }
}