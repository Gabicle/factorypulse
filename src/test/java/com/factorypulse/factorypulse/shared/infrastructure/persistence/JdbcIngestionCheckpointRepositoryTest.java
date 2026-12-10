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

    @Test
    void shouldInitializeNewSource() {
        var checkpoint =
                repository.loadOrInitialize("manufacturing");

        assertEquals("manufacturing", checkpoint.sourceKey());
        assertEquals(0L, checkpoint.lastProcessedSequence());
        assertNotNull(checkpoint.updatedAt());
    }

    @Test
    void shouldAdvanceAndPreserveExistingCheckpoint() {
        repository.loadOrInitialize("manufacturing");

        assertTrue(
                repository.advance("manufacturing", 0L, 100L)
        );

        var checkpoint =
                repository.loadOrInitialize("manufacturing");

        assertEquals(100L, checkpoint.lastProcessedSequence());

        assertEquals(
                checkpoint,
                repository.loadOrInitialize("manufacturing")
        );
    }

    @Test
    void shouldMaintainIndependentCheckpoints() {
        repository.loadOrInitialize("manufacturing");
        repository.loadOrInitialize("inventory");

        assertTrue(
                repository.advance("manufacturing", 0L, 100L)
        );

        assertTrue(
                repository.advance("inventory", 0L, 200L)
        );

        assertTrue(
                repository.advance("manufacturing", 100L, 120L)
        );

        assertEquals(
                120L,
                repository.loadOrInitialize("manufacturing")
                        .lastProcessedSequence()
        );

        assertEquals(
                200L,
                repository.loadOrInitialize("inventory")
                        .lastProcessedSequence()
        );
    }

    @Test
    void shouldRejectUnexpectedSequence() {
        repository.loadOrInitialize("manufacturing");

        assertTrue(
                repository.advance("manufacturing", 0L, 100L)
        );

        assertFalse(
                repository.advance("manufacturing", 0L, 200L)
        );

        assertEquals(
                100L,
                repository.loadOrInitialize("manufacturing")
                        .lastProcessedSequence()
        );
    }

    @Test
    void shouldRejectAdvancementBeforeInitialization() {

        assertFalse(
                repository.advance("uninitialized", 0L, 10L)
        );

        long count = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM ingestion_checkpoints
                WHERE source_key = :sourceKey
                """)
                .param("sourceKey", "uninitialized")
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
                        "manufacturing",
                        expected,
                        next
                )
        );
    }

    @Test
    void shouldRejectBlankSourceKey() {
        assertThrows(IllegalArgumentException.class, () ->
                repository.loadOrInitialize(" ")
        );

        assertThrows(IllegalArgumentException.class, () ->
                repository.advance(" ", 0L, 100L)
        );
    }
}