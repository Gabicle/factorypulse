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

        assertTrue(repository.upsertIfNewer(order));

        assertEquals(
                order,
                repository.findById(order.id()).orElseThrow()
        );
    }

    @Test
    void shouldUpdateWhenIncomingVersionIsNewer() {
        var original = snapshot(1L, 10);
        var updated = snapshot(2L, 20);

        assertTrue(repository.upsertIfNewer(original));
        assertTrue(repository.upsertIfNewer(updated));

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

        assertTrue(repository.upsertIfNewer(newer));
        assertFalse(repository.upsertIfNewer(older));

        assertEquals(
                newer,
                repository.findById(newer.id()).orElseThrow()
        );
    }

    @Test
    void shouldRejectIdenticalSnapshot() {
        var order = snapshot(1L, 10);

        assertTrue(repository.upsertIfNewer(order));
        assertFalse(repository.upsertIfNewer(order));

        assertEquals(
                order,
                repository.findById(order.id()).orElseThrow()
        );
    }

    @Test
    void shouldRejectSameVersionWithDifferentPayload() {
        var original = snapshot(1L, 10);
        var conflicting = snapshot(1L, 50);

        assertTrue(repository.upsertIfNewer(original));
        assertFalse(repository.upsertIfNewer(conflicting));

        assertEquals(
                original,
                repository.findById(original.id()).orElseThrow()
        );
    }

    @Test
    void shouldRejectNullOrder() {
        assertThrows(NullPointerException.class, () ->
                repository.upsertIfNewer(null)
        );
    }


    private ProductionOrder snapshot(long version, int quantity) {
        return new ProductionOrder(
                new ProductionOrderId("PO-1042"),
                new ProductId("ENGINE-X100"),
                quantity,
                LocalDate.of(2027, 1, 15),
                Priority.NORMAL,
                ProductionOrderStatus.PLANNED,
                version,
                Instant.parse("2026-12-08T10:00:00Z")
                        .plusSeconds(version)
        );
    }
}