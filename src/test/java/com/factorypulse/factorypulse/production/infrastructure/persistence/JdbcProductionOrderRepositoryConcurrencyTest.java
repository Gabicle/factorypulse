package com.factorypulse.factorypulse.production.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.*;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CompletableFuture;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class JdbcProductionOrderRepositoryConcurrencyTest {

    @Autowired
    private ProductionOrderRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void shouldPreserveHighestVersionUnderConcurrentWrites() throws Exception {

        var id = new ProductionOrderId("PO-CONCURRENT-" + UUID.randomUUID());

        var original = snapshot(id, 3L, 10);
        var version4 = snapshot(id, 4L, 20);
        var version5 = snapshot(id, 5L, 30);

        var readyLatch = new CountDownLatch(2);
        var startLatch = new CountDownLatch(1);

        var executor = Executors.newFixedThreadPool(2);

        try {
            assertEquals(APPLIED, repository.applySnapshot(original));

            var futureA = executor.submit(() -> {
                readyLatch.countDown();

                assertTrue(startLatch.await(10, TimeUnit.SECONDS));

                return repository.applySnapshot(version4);
            });

            var futureB = executor.submit(() -> {
                readyLatch.countDown();

                assertTrue(startLatch.await(10, TimeUnit.SECONDS));

                return repository.applySnapshot(version5);
            });

            assertTrue(readyLatch.await(10, TimeUnit.SECONDS));

            startLatch.countDown();

            var outcomeA = futureA.get(15, TimeUnit.SECONDS);
            var outcomeB = futureB.get(15, TimeUnit.SECONDS);

            assertTrue(outcomeA == APPLIED || outcomeA == STALE);
            assertEquals(APPLIED, outcomeB);

            var stored = repository.findById(id).orElseThrow();

            assertEquals(version5, stored);

        } finally {
            startLatch.countDown();
            executor.shutdownNow();

            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS), "Worker threads did not terminate");

            jdbcClient.sql("""
                    DELETE FROM production_orders
                    WHERE id = :id
                    """).param("id", id.value()).update();
        }
    }

    @Test
    void shouldRejectStaleWriteAfterWaitingForRowLock()
            throws Exception {

        var id = new ProductionOrderId(
                "PO-LOCK-" + UUID.randomUUID()
        );

        var original = snapshot(id, 3L, 10);
        var older = snapshot(id, 4L, 20);
        var newer = snapshot(id, 5L, 30);

        var transactionTemplate =
                new TransactionTemplate(transactionManager);

        var releaseNewerTransaction = new CountDownLatch(1);

        var newerBackendPid = new CompletableFuture<Integer>();
        var olderBackendPid = new CompletableFuture<Integer>();

        var executor = Executors.newFixedThreadPool(2);

        try {
            assertEquals(APPLIED, repository.applySnapshot(original));

            var newerFuture = executor.submit(() ->
                    transactionTemplate.execute(status -> {

                        int pid = currentBackendPid();

                        var outcome = repository.applySnapshot(newer);

                        assertEquals(APPLIED, outcome);

                        newerBackendPid.complete(pid);

                        awaitLatch(releaseNewerTransaction);

                        return outcome;
                    })
            );

            int newerPid = newerBackendPid.get(10, TimeUnit.SECONDS);

            var olderFuture = executor.submit(() ->
                    transactionTemplate.execute(status -> {

                        olderBackendPid.complete(currentBackendPid());

                        return repository.applySnapshot(older);
                    })
            );

            int olderPid = olderBackendPid.get(10, TimeUnit.SECONDS);

            awaitBlocking(olderPid, newerPid);

            releaseNewerTransaction.countDown();

            assertEquals(
                    APPLIED,
                    newerFuture.get(15, TimeUnit.SECONDS)
            );

            assertEquals(
                    STALE,
                    olderFuture.get(15, TimeUnit.SECONDS)
            );

            assertEquals(
                    newer,
                    repository.findById(id).orElseThrow()
            );

        } finally {
            releaseNewerTransaction.countDown();
            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(15, TimeUnit.SECONDS),
                    "Worker threads did not terminate"
            );

            jdbcClient.sql("""
                DELETE FROM production_orders
                WHERE id = :id
                """)
                    .param("id", id.value())
                    .update();
        }
    }

    private int currentBackendPid() {
        return jdbcClient.sql("SELECT pg_backend_pid()")
                .query(Integer.class)
                .single();
    }

    private void awaitBlocking(int blockedPid, int blockerPid)
            throws InterruptedException {

        long startedAt = System.nanoTime();
        long timeout = TimeUnit.SECONDS.toNanos(10);

        while (System.nanoTime() - startedAt < timeout) {

            boolean blocked = jdbcClient.sql("""
                SELECT :blocker = ANY(pg_blocking_pids(:blocked))
                """)
                    .param("blocker", blockerPid)
                    .param("blocked", blockedPid)
                    .query(Boolean.class)
                    .single();

            if (blocked) {
                return;
            }

            Thread.sleep(25);
        }

        fail("Expected PostgreSQL lock contention was not observed");
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            assertTrue(
                    latch.await(30, TimeUnit.SECONDS),
                    "Timed out waiting to release transaction"
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(
                    "Worker thread interrupted", exception
            );
        }
    }

    private ProductionOrder snapshot(ProductionOrderId id, long version, int quantity) {
        return new ProductionOrder(id, new ProductId("ENGINE-X100"), quantity, LocalDate.of(2027, 1, 15), Priority.NORMAL, ProductionOrderStatus.PLANNED, version, Instant.parse("2026-12-08T10:00:00Z").plusSeconds(version));
    }
}