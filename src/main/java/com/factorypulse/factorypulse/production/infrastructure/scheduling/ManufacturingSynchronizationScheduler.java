package com.factorypulse.factorypulse.production.infrastructure.scheduling;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingSynchronizationAlreadyInProgressException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.Objects;

public final class ManufacturingSynchronizationScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(
                    ManufacturingSynchronizationScheduler.class
            );

    private final ManufacturingOrderSynchronization synchronization;

    public ManufacturingSynchronizationScheduler(
            ManufacturingOrderSynchronization synchronization
    ) {
        this.synchronization = Objects.requireNonNull(synchronization);
    }

    @Scheduled(
            initialDelayString = "${factorypulse.manufacturing.scheduling.initial-delay-ms}",
            fixedDelayString = "${factorypulse.manufacturing.scheduling.fixed-delay-ms}"
    )
    public void runSynchronization() {

        try {
            var result = synchronization.synchronize();

            log.info(
                    """
                    Manufacturing synchronization completed: total={}, applied={}, stale={}, duplicate={}, conflict={}, invalid={}""",
                    result.totalProcessed(),
                    result.applied(),
                    result.stale(),
                    result.duplicate(),
                    result.conflict(),
                    result.invalid()
            );

        } catch (ManufacturingSynchronizationAlreadyInProgressException exception) {

            log.info(
                    "Scheduled synchronization skipped: another execution is active"
            );

        } catch (RuntimeException exception) {

            log.error(
                    "Scheduled manufacturing synchronization failed",
                    exception
            );
        }
    }
}