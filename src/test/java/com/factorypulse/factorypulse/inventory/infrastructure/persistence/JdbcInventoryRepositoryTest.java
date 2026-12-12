package com.factorypulse.factorypulse.inventory.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static com.factorypulse.factorypulse.inventory.application.port.InventoryWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcInventoryRepositoryTest {

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    @Autowired
    private InventoryRepository repository;

    @Test
    void shouldReturnEmptyWhenInventoryDoesNotExist() {
        assertTrue(repository.findByComponentId(COMPONENT_ID).isEmpty());
    }

    @Test
    void shouldInsertNewSnapshot() {
        var snapshot = snapshot(1L, 1000L);

        assertEquals(APPLIED, repository.applySnapshot(snapshot));

        var stored = repository.findByComponentId(COMPONENT_ID)
                .orElseThrow();

        assertEquals(snapshot, stored);
        assertEquals(700L, stored.availableQuantity());
    }

    @Test
    void shouldUpdateWhenVersionIsNewer() {
        var original = snapshot(1L, 1000L);
        var updated = snapshot(2L, 800L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(APPLIED, repository.applySnapshot(updated));

        assertEquals(
                updated,
                repository.findByComponentId(COMPONENT_ID).orElseThrow()
        );
    }

    @Test
    void shouldRejectStaleSnapshot() {
        var newer = snapshot(2L, 800L);
        var older = snapshot(1L, 1000L);

        assertEquals(APPLIED, repository.applySnapshot(newer));
        assertEquals(STALE, repository.applySnapshot(older));

        assertEquals(
                newer,
                repository.findByComponentId(COMPONENT_ID).orElseThrow()
        );
    }

    @Test
    void shouldDetectDuplicateSnapshot() {
        var snapshot = snapshot(1L, 1000L);

        assertEquals(APPLIED, repository.applySnapshot(snapshot));
        assertEquals(DUPLICATE, repository.applySnapshot(snapshot));

        assertEquals(
                snapshot,
                repository.findByComponentId(COMPONENT_ID).orElseThrow()
        );
    }

    @Test
    void shouldDetectConflictingSnapshot() {
        var original = snapshot(1L, 1000L);
        var conflicting = snapshot(1L, 800L);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(CONFLICT, repository.applySnapshot(conflicting));

        assertEquals(
                original,
                repository.findByComponentId(COMPONENT_ID).orElseThrow()
        );
    }

    @Test
    void shouldRejectUnsupportedTimestampPrecision() {
        var snapshot = new InventorySnapshot(
                COMPONENT_ID,
                1000L,
                250L,
                50L,
                1L,
                Instant.parse("2026-12-12T10:00:00.123456789Z")
        );

        assertThrows(IllegalArgumentException.class,
                () -> repository.applySnapshot(snapshot));

        assertTrue(repository.findByComponentId(COMPONENT_ID).isEmpty());
    }

    @Test
    void shouldRejectNullSnapshot() {
        assertThrows(NullPointerException.class,
                () -> repository.applySnapshot(null));
    }

    @Test
    void shouldRejectNullComponentId() {
        assertThrows(NullPointerException.class,
                () -> repository.findByComponentId(null));
    }

    private InventorySnapshot snapshot(
            long version,
            long onHandQuantity
    ) {
        return new InventorySnapshot(
                COMPONENT_ID,
                onHandQuantity,
                250L,
                50L,
                version,
                Instant.parse("2026-12-12T10:00:00Z")
                        .plusSeconds(version)
        );
    }
}