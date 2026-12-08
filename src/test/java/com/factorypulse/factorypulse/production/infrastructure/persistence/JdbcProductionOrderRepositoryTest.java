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
}