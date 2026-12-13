package com.factorypulse.factorypulse.quality.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.quality.domain.QualityInspection;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static com.factorypulse.factorypulse.quality.application.port.QualityInspectionWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcQualityInspectionRepositoryTest {

    private static final QualityInspectionId INSPECTION_ID =
            new QualityInspectionId("QI-1001");

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    private static final Instant INSPECTED_AT =
            Instant.parse("2026-12-10T09:00:00Z");

    @Autowired
    private QualityInspectionRepository repository;

    @Test
    void shouldReturnEmptyWhenInspectionDoesNotExist() {
        assertTrue(repository.findById(INSPECTION_ID).isEmpty());

        assertTrue(
                repository.findByComponentId(COMPONENT_ID).isEmpty()
        );
    }

    @Test
    void shouldInsertNewInspection() {
        var inspection = snapshot(1L, 50L);

        assertEquals(APPLIED, repository.applySnapshot(inspection));

        var stored = repository.findById(INSPECTION_ID)
                .orElseThrow();

        assertEquals(inspection, stored);
        assertEquals(950L, stored.acceptedQuantity());
    }

    @Test
    void shouldUpdateWhenVersionIsNewer() {
        var original = snapshot(1L, 50L);
        var updated = snapshot(2L, 80L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(APPLIED, repository.applySnapshot(updated));

        assertEquals(
                updated,
                repository.findById(INSPECTION_ID).orElseThrow()
        );

        assertEquals(
                List.of(updated),
                repository.findByComponentId(COMPONENT_ID)
        );
    }

    @Test
    void shouldRejectStaleSnapshot() {
        var newer = snapshot(2L, 80L);
        var older = snapshot(1L, 50L);

        assertEquals(APPLIED, repository.applySnapshot(newer));
        assertEquals(STALE, repository.applySnapshot(older));

        assertEquals(
                newer,
                repository.findById(INSPECTION_ID).orElseThrow()
        );
    }

    @Test
    void shouldDetectDuplicateSnapshot() {
        var inspection = snapshot(1L, 50L);

        assertEquals(APPLIED, repository.applySnapshot(inspection));
        assertEquals(DUPLICATE, repository.applySnapshot(inspection));

        assertEquals(
                inspection,
                repository.findById(INSPECTION_ID).orElseThrow()
        );
    }

    @Test
    void shouldDetectConflictingSnapshot() {
        var original = snapshot(1L, 50L);
        var conflicting = snapshot(1L, 80L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(CONFLICT, repository.applySnapshot(conflicting));

        assertEquals(
                original,
                repository.findById(INSPECTION_ID).orElseThrow()
        );
    }

    @Test
    void shouldFindComponentInspectionsInDescendingTimeOrder() {
        var older = snapshot(1L, 50L);

        var newer = new QualityInspection(
                new QualityInspectionId("QI-1002"),
                COMPONENT_ID,
                500L,
                10L,
                INSPECTED_AT.plusSeconds(3600),
                1L,
                INSPECTED_AT.plusSeconds(7200)
        );

        var unrelated = new QualityInspection(
                new QualityInspectionId("QI-1003"),
                new ComponentId("BL-100"),
                200L,
                5L,
                INSPECTED_AT,
                1L,
                INSPECTED_AT.plusSeconds(60)
        );

        repository.applySnapshot(older);
        repository.applySnapshot(newer);
        repository.applySnapshot(unrelated);

        assertEquals(
                List.of(newer, older),
                repository.findByComponentId(COMPONENT_ID)
        );
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRejectUnsupportedTimestampPrecision(
            boolean invalidInspectionTime
    ) {
        var inspection = new QualityInspection(
                INSPECTION_ID,
                COMPONENT_ID,
                1000L,
                50L,
                invalidInspectionTime
                        ? INSPECTED_AT.plusNanos(123)
                        : INSPECTED_AT,
                1L,
                INSPECTED_AT.plusSeconds(60)
                        .plusNanos(invalidInspectionTime ? 0 : 123)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.applySnapshot(inspection)
        );

        assertTrue(repository.findById(INSPECTION_ID).isEmpty());
    }

    @Test
    void shouldRejectNullInspection() {
        assertThrows(
                NullPointerException.class,
                () -> repository.applySnapshot(null)
        );
    }

    @Test
    void shouldRejectNullIdentifiers() {
        assertThrows(
                NullPointerException.class,
                () -> repository.findById(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> repository.findByComponentId(null)
        );
    }

    private QualityInspection snapshot(
            long version,
            long rejectedQuantity
    ) {
        return new QualityInspection(
                INSPECTION_ID,
                COMPONENT_ID,
                1000L,
                rejectedQuantity,
                INSPECTED_AT,
                version,
                INSPECTED_AT.plusSeconds(version)
        );
    }
}