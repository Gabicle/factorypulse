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
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcProductionOrderRepositoryTest {

    @Autowired
    private ProductionOrderRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void shouldFindExistingProductionOrder() {

        jdbcClient.sql("""
                        INSERT INTO production_orders (
                            id,
                            product_id,
                            quantity,
                            planned_start_date,
                            priority,
                            status,
                            source_version,
                            source_updated_at
                        )
                        VALUES (
                            'PO-1042',
                            'ENGINE-X100',
                            5,
                            DATE '2027-01-15',
                            'HIGH',
                            'PLANNED',
                            1,
                            TIMESTAMPTZ '2026-12-08 12:00:00+02:00'
                        )
                        """)
                .update();

        var expected = new ProductionOrder(
                new ProductionOrderId("PO-1042"),
                new ProductId("ENGINE-X100"),
                5,
                LocalDate.of(2027, 1, 15),
                Priority.HIGH,
                ProductionOrderStatus.PLANNED,
                1L,
                Instant.parse("2026-12-08T10:00:00Z")
        );

        var result = repository.findById(
                new ProductionOrderId("PO-1042")
        );

        assertEquals(expected, result.orElseThrow());
    }

    @Test
    void shouldReturnEmptyWhenOrderDoesNotExist() {
        var result = repository.findById(
                new ProductionOrderId("NONEXISTENT")
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () ->
                repository.findById(null)
        );
    }


    @Test
    void shouldInsertNewProductionOrder() {
        var order = snapshot(1L, 10);

        assertEquals(APPLIED, repository.applySnapshot(order));

        assertEquals(
                order,
                repository.findById(order.id()).orElseThrow()
        );
    }

    @Test
    void shouldUpdateWhenIncomingVersionIsNewer() {
        var original = snapshot(1L, 10);
        var updated = snapshot(2L, 20);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(APPLIED, repository.applySnapshot(updated));

        assertEquals(
                updated,
                repository.findById(original.id()).orElseThrow()
        );

        long count = jdbcClient.sql("""
                        SELECT COUNT(*)
                        FROM production_orders
                        WHERE id = :id
                        """)
                .param("id", original.id().value())
                .query(Long.class)
                .single();

        assertEquals(1L, count);
    }

    @Test
    void shouldRejectStaleVersion() {
        var newer = snapshot(2L, 20);
        var older = snapshot(1L, 10);

        assertEquals(APPLIED, repository.applySnapshot(newer));
        assertEquals(STALE, repository.applySnapshot(older));

        assertEquals(
                newer,
                repository.findById(newer.id()).orElseThrow()
        );
    }

    @Test
    void shouldDetectDuplicateSnapshot() {
        var order = snapshot(1L, 10);

        assertEquals(APPLIED, repository.applySnapshot(order));
        assertEquals(DUPLICATE, repository.applySnapshot(order));

        assertEquals(
                order,
                repository.findById(order.id()).orElseThrow()
        );
    }

    @Test
    void shouldDetectConflictingSnapshot() {
        var original = snapshot(1L, 10);
        var conflicting = snapshot(1L, 50);

        assertEquals(APPLIED, repository.applySnapshot(original));
        assertEquals(CONFLICT, repository.applySnapshot(conflicting));

        assertEquals(
                original,
                repository.findById(original.id()).orElseThrow()
        );
    }

    @Test
    void shouldRejectNullOrder() {
        assertThrows(NullPointerException.class, () ->
                repository.applySnapshot(null)
        );
    }


    @Test
    void shouldPreserveMicrosecondTimestampPrecision() {
        var order = snapshot(
                1L,
                10,
                Instant.parse("2026-12-08T10:00:00.123456Z")
        );

        assertEquals(APPLIED, repository.applySnapshot(order));

        assertEquals(
                order,
                repository.findById(order.id()).orElseThrow()
        );

        assertEquals(DUPLICATE, repository.applySnapshot(order));
    }

    @Test
    void shouldRejectUnsupportedTimestampPrecision() {
        var order = snapshot(
                1L,
                10,
                Instant.parse("2026-12-08T10:00:00.123456789Z")
        );

        assertThrows(IllegalArgumentException.class, () ->
                repository.applySnapshot(order)
        );

        assertTrue(repository.findById(order.id()).isEmpty());
    }


    private ProductionOrder snapshot(long version, int quantity) {
        return snapshot(
                version,
                quantity,
                Instant.parse("2026-12-08T10:00:00Z")
                        .plusSeconds(version)
        );
    }

    private ProductionOrder snapshot(
            long version,
            int quantity,
            Instant sourceUpdatedAt
    ) {
        return new ProductionOrder(
                new ProductionOrderId("PO-1042"),
                new ProductId("ENGINE-X100"),
                quantity,
                LocalDate.of(2027, 1, 15),
                Priority.NORMAL,
                ProductionOrderStatus.PLANNED,
                version,
                sourceUpdatedAt
        );
    }
}