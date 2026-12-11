package com.factorypulse.factorypulse.shared.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;

import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Timeout(30)
class JdbcIngestionCheckpointRepositoryConcurrencyTest {

    private static final IngestionFeedKey SOURCE_KEY = new IngestionFeedKey("checkpoint-concurrency-test");

    @Autowired
    private IngestionCheckpointRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        jdbcClient.sql("""
                        DELETE FROM ingestion_checkpoints
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY.value())
                .update();
    }

    @Test
    void shouldAllowOnlyOneConcurrentAdvancement() throws Exception {

        repository.loadOrInitialize(SOURCE_KEY);

        assertTrue(
                repository.advance(SOURCE_KEY, 0L, 100L)
        );

        var results = runConcurrently(
                () -> repository.advance(SOURCE_KEY, 100L, 120L),
                () -> repository.advance(SOURCE_KEY, 100L, 150L)
        );

        boolean firstSucceeded = results.get(0);
        boolean secondSucceeded = results.get(1);

        assertNotEquals(firstSucceeded, secondSucceeded);

        long expectedSequence = firstSucceeded ? 120L : 150L;

        assertEquals(
                expectedSequence,
                repository.loadOrInitialize(SOURCE_KEY)
                        .lastProcessedSequence()
        );
    }

    @Test
    void shouldInitializeOnlyOneCheckpointConcurrently()
            throws Exception {

        var results = runConcurrently(
                () -> repository.loadOrInitialize(SOURCE_KEY),
                () -> repository.loadOrInitialize(SOURCE_KEY)
        );

        var first = results.get(0);
        var second = results.get(1);

        assertEquals(0L, first.lastProcessedSequence());
        assertEquals(first, second);

        long count = jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM ingestion_checkpoints
                        WHERE source_key = :sourceKey
                        """)
                .param("sourceKey", SOURCE_KEY.value())
                .query(Long.class)
                .single();

        assertEquals(1L, count);
    }

    private <T> List<T> runConcurrently(
            Callable<T> firstOperation,
            Callable<T> secondOperation
    ) throws Exception {

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {

            var first = executor.submit(() -> {
                ready.countDown();

                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Timed out waiting for start signal"
                    );
                }

                return firstOperation.call();
            });

            var second = executor.submit(() -> {
                ready.countDown();

                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Timed out waiting for start signal"
                    );
                }

                return secondOperation.call();
            });

            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }

            return List.of(
                    first.get(10, TimeUnit.SECONDS),
                    second.get(10, TimeUnit.SECONDS)
            );
        }
    }
}