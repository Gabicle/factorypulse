package com.factorypulse.factorypulse.shared.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcIngestionCheckpointRepositoryTest {

    @Autowired
    private IngestionCheckpointRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    private static final IngestionFeedKey MANUFACTURING =
            new IngestionFeedKey("manufacturing");

    private static final IngestionFeedKey INVENTORY =
            new IngestionFeedKey("inventory");

    private static final IngestionFeedKey UNINITIALIZED =
            new IngestionFeedKey("uninitialized");

    @Test
    void shouldInitializeNewSource() {
        var checkpoint =
                repository.loadOrInitialize(MANUFACTURING);

        assertEquals(MANUFACTURING, checkpoint.feedKey());
        assertEquals(0L, checkpoint.lastProcessedSequence());
        assertNotNull(checkpoint.updatedAt());
    }

    @Test
    void shouldAdvanceAndPreserveExistingCheckpoint() {
        repository.loadOrInitialize(MANUFACTURING);

        assertTrue(
                repository.advance(MANUFACTURING, 0L, 100L)
        );

        var checkpoint =
                repository.loadOrInitialize(MANUFACTURING);

        assertEquals(100L, checkpoint.lastProcessedSequence());

        assertEquals(
                checkpoint,
                repository.loadOrInitialize(MANUFACTURING)
        );
    }

    @Test
    void shouldMaintainIndependentCheckpoints() {
        repository.loadOrInitialize(MANUFACTURING);
        repository.loadOrInitialize(INVENTORY);

        assertTrue(
                repository.advance(MANUFACTURING, 0L, 100L)
        );

        assertTrue(
                repository.advance(INVENTORY, 0L, 200L)
        );

        assertTrue(
                repository.advance(MANUFACTURING, 100L, 120L)
        );

        assertEquals(
                120L,
                repository.loadOrInitialize(MANUFACTURING)
                        .lastProcessedSequence()
        );

        assertEquals(
                200L,
                repository.loadOrInitialize(INVENTORY)
                        .lastProcessedSequence()
        );
    }

    @Test
    void shouldRejectUnexpectedSequence() {
        repository.loadOrInitialize(MANUFACTURING);

        assertTrue(
                repository.advance(MANUFACTURING, 0L, 100L)
        );

        assertFalse(
                repository.advance(MANUFACTURING, 0L, 200L)
        );

        assertEquals(
                100L,
                repository.loadOrInitialize(MANUFACTURING)
                        .lastProcessedSequence()
        );
    }

    @Test
    void shouldRejectAdvancementBeforeInitialization() {

        assertFalse(
                repository.advance(UNINITIALIZED, 0L, 10L)
        );

        long count = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM ingestion_checkpoints
                WHERE source_key = :sourceKey
                """)
                .param("sourceKey", UNINITIALIZED.value())
                .query(Long.class)
                .single();

        assertEquals(0L, count);
    }

    @ParameterizedTest
    @CsvSource({
            "-1, 1",
            "0, 0",
            "10, 9",
            "0, -1"
    })
    void shouldRejectInvalidSequenceTransitions(
            long expected,
            long next
    ) {
        assertThrows(IllegalArgumentException.class, () ->
                repository.advance(
                        MANUFACTURING,
                        expected,
                        next
                )
        );
    }

    @Test
    void shouldRejectNullFeedKey() {
        assertThrows(NullPointerException.class, () ->
                repository.loadOrInitialize(null)
        );

        assertThrows(NullPointerException.class, () ->
                repository.advance(null, 0L, 100L)
        );
    }
}