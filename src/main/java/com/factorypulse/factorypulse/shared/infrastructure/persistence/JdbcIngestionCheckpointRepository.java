package com.factorypulse.factorypulse.shared.infrastructure.persistence;

import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpoint;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Objects;

@Repository
public class JdbcIngestionCheckpointRepository
        implements IngestionCheckpointRepository {

    private final JdbcClient jdbcClient;

    public JdbcIngestionCheckpointRepository(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    @Transactional
    public IngestionCheckpoint loadOrInitialize(String sourceKey) {

        String normalizedKey =
                IngestionCheckpoint.normalizeSourceKey(sourceKey);

        jdbcClient.sql("""
                INSERT INTO ingestion_checkpoints (source_key)
                VALUES (:sourceKey)
                ON CONFLICT (source_key) DO NOTHING
                """)
                .param("sourceKey", normalizedKey)
                .update();

        return jdbcClient.sql("""
                SELECT source_key,
                       last_processed_sequence,
                       updated_at
                FROM ingestion_checkpoints
                WHERE source_key = :sourceKey
                """)
                .param("sourceKey", normalizedKey)
                .query((rs, rowNum) -> new IngestionCheckpoint(
                        rs.getString("source_key"),
                        rs.getLong("last_processed_sequence"),
                        rs.getObject(
                                "updated_at",
                                OffsetDateTime.class
                        ).toInstant()
                ))
                .single();
    }

    @Override
    @Transactional
    public boolean advance(
            String sourceKey,
            long expectedSequence,
            long nextSequence
    ) {

        String normalizedKey =
                IngestionCheckpoint.normalizeSourceKey(sourceKey);

        if (expectedSequence < 0) {
            throw new IllegalArgumentException(
                    "Expected sequence cannot be negative"
            );
        }

        if (nextSequence <= expectedSequence) {
            throw new IllegalArgumentException(
                    "Next sequence must exceed expected sequence"
            );
        }

        int affectedRows = jdbcClient.sql("""
                UPDATE ingestion_checkpoints
                SET last_processed_sequence = :nextSequence,
                    updated_at = CURRENT_TIMESTAMP
                WHERE source_key = :sourceKey
                  AND last_processed_sequence = :expectedSequence
                """)
                .param("sourceKey", normalizedKey)
                .param("expectedSequence", expectedSequence)
                .param("nextSequence", nextSequence)
                .update();

        return affectedRows == 1;
    }
}