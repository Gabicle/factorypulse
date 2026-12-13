package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;

import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = "factorypulse.quality.enabled=true"
)
@ActiveProfiles("test")
@Import({
        PostgresTestConfiguration.class,
        QualitySourceTestConfiguration.class
})
class QualityInspectionIngestionIntegrationTest {

    @Autowired
    private QualityInspectionIngestion ingestion;

    @Autowired
    private QualityInspectionRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    @Qualifier("qualitySourceContainer")
    private PostgreSQLContainer sourceContainer;

    private JdbcClient sourceAdmin;

    @BeforeEach
    void setUp() {

        sourceAdmin = JdbcClient.create(
                new DriverManagerDataSource(
                        sourceContainer.getJdbcUrl(),
                        sourceContainer.getUsername(),
                        sourceContainer.getPassword()
                )
        );

        sourceAdmin.sql("""
                CREATE TABLE IF NOT EXISTS inspection_results (
                    inspection_ref TEXT PRIMARY KEY,
                    material_code TEXT NOT NULL,
                    inspected_units BIGINT NOT NULL,
                    failed_units BIGINT NOT NULL,
                    inspected_at TIMESTAMPTZ NOT NULL,
                    revision BIGINT NOT NULL,
                    last_modified TIMESTAMPTZ NOT NULL
                )
                """).update();

        sourceAdmin.sql("DELETE FROM inspection_results")
                .update();

        jdbcClient.sql("DELETE FROM quality_inspections")
                .update();
    }

    @Test
    void shouldSynchronizeAndReplayIdempotently() {

        insertInspection("QI-1001", 50L, 1L);
        insertInspection("QI-1002", 20L, 1L);

        assertEquals(
                new QualityInspectionBatchResult(2, 0, 0, 0, 0),
                ingestion.synchronize()
        );

        assertEquals(
                new QualityInspectionBatchResult(0, 0, 2, 0, 0),
                ingestion.synchronize()
        );

        var inspection = repository.findById(
                new QualityInspectionId("QI-1001")
        ).orElseThrow();

        assertEquals(50L, inspection.rejectedQuantity());
        assertEquals(950L, inspection.acceptedQuantity());
        assertEquals(2L, countInspections());
    }

    @Test
    void shouldApplyNewerInspectionRevision() {

        insertInspection("QI-1001", 50L, 1L);

        ingestion.synchronize();

        sourceAdmin.sql("""
                UPDATE inspection_results
                SET failed_units = 80,
                    revision = 2
                WHERE inspection_ref = 'QI-1001'
                """).update();

        assertEquals(
                new QualityInspectionBatchResult(1, 0, 0, 0, 0),
                ingestion.synchronize()
        );

        var inspection = repository.findById(
                new QualityInspectionId("QI-1001")
        ).orElseThrow();

        assertEquals(80L, inspection.rejectedQuantity());
        assertEquals(2L, inspection.sourceVersion());
        assertEquals(1L, countInspections());
    }

    @Test
    void shouldHandleMixedOutcomes() {

        insertInspection("QI-1001", 50L, 2L);
        insertInspection("QI-1002", 20L, 1L);
        insertInspection("QI-1003", 10L, 1L);

        ingestion.synchronize();

        // Stale record
        sourceAdmin.sql("""
                UPDATE inspection_results
                SET revision = 1
                WHERE inspection_ref = 'QI-1001'
                """).update();

        // Same version, different content
        sourceAdmin.sql("""
                UPDATE inspection_results
                SET failed_units = 90
                WHERE inspection_ref = 'QI-1002'
                """).update();

        // QI-1003 remains a duplicate

        // Invalid record: rejected quantity exceeds inspected quantity
        insertInspection("QI-1004", 1500L, 1L);

        // Valid new record
        insertInspection("QI-1005", 5L, 1L);

        assertEquals(
                new QualityInspectionBatchResult(1, 1, 1, 1, 1),
                ingestion.synchronize()
        );

        var conflicting = repository.findById(
                new QualityInspectionId("QI-1002")
        ).orElseThrow();

        assertEquals(20L, conflicting.rejectedQuantity());

        assertTrue(
                repository.findById(
                        new QualityInspectionId("QI-1004")
                ).isEmpty()
        );

        assertEquals(4L, countInspections());
    }

    @Test
    void shouldNotPersistWhenSourceReadFails() {

        sourceAdmin.sql("DROP TABLE inspection_results")
                .update();

        assertThrows(
                DataAccessException.class,
                ingestion::synchronize
        );

        assertEquals(0L, countInspections());
    }

    @Test
    void shouldHandleEmptySource() {

        assertEquals(
                new QualityInspectionBatchResult(0, 0, 0, 0, 0),
                ingestion.synchronize()
        );

        assertEquals(0L, countInspections());
    }

    private void insertInspection(
            String id,
            long rejectedQuantity,
            long revision
    ) {
        sourceAdmin.sql("""
                        INSERT INTO inspection_results (
                            inspection_ref,
                            material_code,
                            inspected_units,
                            failed_units,
                            inspected_at,
                            revision,
                            last_modified
                        )
                        VALUES (
                            :id,
                            'BR-208',
                            1000,
                            :rejectedQuantity,
                            TIMESTAMPTZ '2026-12-10 09:00:00+00',
                            :revision,
                            TIMESTAMPTZ '2026-12-10 10:00:00+00'
                        )
                        """)
                .param("id", id)
                .param("rejectedQuantity", rejectedQuantity)
                .param("revision", revision)
                .update();
    }

    private long countInspections() {
        return jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM quality_inspections
                        """)
                .query(Long.class)
                .single();
    }
}