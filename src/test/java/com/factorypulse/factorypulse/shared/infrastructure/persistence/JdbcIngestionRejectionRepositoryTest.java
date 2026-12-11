package com.factorypulse.factorypulse.shared.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejection;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionCategory;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;
import org.junit.jupiter.api.Test;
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
class JdbcIngestionRejectionRepositoryTest {

    @Autowired
    private IngestionRejectionRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void shouldRecordNewRejection() {
        var rejection = rejection("manufacturer-a", 101L);

        repository.record(rejection);

        var row = jdbcClient.sql("""
                        SELECT *
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", rejection.sourceKey())
                .param("sequence", rejection.sequence())
                .query()
                .singleRow();

        assertEquals("manufacturer-a", row.get("source_key"));
        assertEquals(101L, row.get("sequence"));
        assertEquals("PO-1042", row.get("source_order_id"));
        assertEquals("INVALID", row.get("category"));
        assertEquals("Invalid quantity", row.get("reason"));
        assertEquals("OPEN", row.get("status"));

        assertNotNull(row.get("rejected_at"));
        assertNull(row.get("resolved_at"));
        assertNull(row.get("resolution_note"));
    }

    @Test
    void shouldNotCreateDuplicateRejection() {
        var rejection = rejection("manufacturer-a", 101L);

        repository.record(rejection);
        repository.record(rejection);

        assertEquals(1L, countRejections("manufacturer-a", 101L));
    }

    @Test
    void shouldPreserveOriginalRejectionReason() {
        repository.record(rejection("manufacturer-a", 101L));

        repository.record(new IngestionRejection(
                "manufacturer-a",
                101L,
                "PO-1042",
                IngestionRejectionCategory.CONFLICT,
                "Different rejection reason"
        ));

        var row = jdbcClient.sql("""
                        SELECT category, reason
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", "manufacturer-a")
                .param("sequence", 101L)
                .query()
                .singleRow();

        assertEquals("INVALID", row.get("category"));
        assertEquals("Invalid quantity", row.get("reason"));
    }

    @Test
    void shouldAllowSameSequenceFromDifferentSources() {
        repository.record(rejection("manufacturer-a", 101L));
        repository.record(rejection("manufacturer-b", 101L));

        assertEquals(1L, countRejections("manufacturer-a", 101L));
        assertEquals(1L, countRejections("manufacturer-b", 101L));
    }

    @Test
    void shouldPersistMissingOrderIdentifier() {
        var rejection = new IngestionRejection(
                "manufacturer-a",
                101L,
                null,
                IngestionRejectionCategory.INVALID,
                "Missing order identifier"
        );

        repository.record(rejection);

        var row = jdbcClient.sql("""
                        SELECT source_order_id
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", "manufacturer-a")
                .param("sequence", 101L)
                .query()
                .singleRow();

        assertNull(row.get("source_order_id"));
    }

    @Test
    void shouldPreserveResolvedRejectionDuringReplay() {
        var rejection = rejection("manufacturer-a", 101L);

        repository.record(rejection);

        jdbcClient.sql("""
                        UPDATE ingestion_rejections
                        SET status = 'RESOLVED',
                            resolved_at = CURRENT_TIMESTAMP,
                            resolution_note = 'Manufacturer corrected the data'
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", rejection.sourceKey())
                .param("sequence", rejection.sequence())
                .update();

        repository.record(rejection);

        var row = jdbcClient.sql("""
                        SELECT status, resolved_at, resolution_note
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", rejection.sourceKey())
                .param("sequence", rejection.sequence())
                .query()
                .singleRow();

        assertEquals("RESOLVED", row.get("status"));
        assertNotNull(row.get("resolved_at"));
        assertEquals(
                "Manufacturer corrected the data",
                row.get("resolution_note")
        );

        assertEquals(1L, countRejections("manufacturer-a", 101L));
    }

    @Test
    void shouldRejectNullRejection() {
        assertThrows(NullPointerException.class, () ->
                repository.record(null)
        );
    }

    private long countRejections(String sourceKey, long sequence) {
        return jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM ingestion_rejections
                        WHERE source_key = :sourceKey
                          AND sequence = :sequence
                        """)
                .param("sourceKey", sourceKey)
                .param("sequence", sequence)
                .query(Long.class)
                .single();
    }

    private IngestionRejection rejection(
            String sourceKey,
            long sequence
    ) {
        return new IngestionRejection(
                sourceKey,
                sequence,
                "PO-1042",
                IngestionRejectionCategory.INVALID,
                "Invalid quantity"
        );
    }
}