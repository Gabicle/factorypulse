package com.factorypulse.factorypulse.inventory.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.factorypulse.factorypulse.inventory.application.port.InventoryWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class JdbcInventoryRepositoryConcurrencyTest {

    @Autowired
    private InventoryRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void shouldPreserveHighestVersionUnderConcurrentWrites() throws Exception {

        var componentId = new ComponentId("COMP-CONCURRENT-" + UUID.randomUUID());

        var original = snapshot(componentId, 1L, 1000L);
        var older = snapshot(componentId, 2L, 800L);
        var newer = snapshot(componentId, 3L, 600L);

        var readyLatch = new CountDownLatch(2);
        var startLatch = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);

        try {
            assertEquals(APPLIED, repository.applySnapshot(original));

            var olderFuture = executor.submit(() -> {
                readyLatch.countDown();

                assertTrue(startLatch.await(10, TimeUnit.SECONDS));

                return repository.applySnapshot(older);
            });

            var newerFuture = executor.submit(() -> {
                readyLatch.countDown();

                assertTrue(startLatch.await(10, TimeUnit.SECONDS));

                return repository.applySnapshot(newer);
            });

            assertTrue(readyLatch.await(10, TimeUnit.SECONDS));

            startLatch.countDown();

            var olderOutcome = olderFuture.get(15, TimeUnit.SECONDS);

            var newerOutcome = newerFuture.get(15, TimeUnit.SECONDS);

            assertTrue(olderOutcome == APPLIED || olderOutcome == STALE);

            assertEquals(APPLIED, newerOutcome);

            assertEquals(newer, repository.findByComponentId(componentId).orElseThrow());

        } finally {
            startLatch.countDown();
            executor.shutdownNow();

            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS), "Worker threads did not terminate");

            jdbcClient.sql("""
                    DELETE FROM inventory_snapshots
                    WHERE component_id = :componentId
                    """).param("componentId", componentId.value()).update();
        }
    }

    private InventorySnapshot snapshot(ComponentId componentId, long version, long onHandQuantity) {
        return new InventorySnapshot(componentId, onHandQuantity, 100L, 50L, version, Instant.parse("2026-12-12T10:00:00Z").plusSeconds(version));
    }
}