package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ManufacturingOrderBatchIntegrationTest {

    @Autowired
    private ManufacturingOrderBatchProcessor processor;

    @Autowired
    private ProductionOrderRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        jdbcClient.sql("DELETE FROM production_orders")
                .update();
    }

    @Test
    void shouldPersistValidOrdersAndSkipInvalidOrders() {
        var orders = batch();

        var result = processor.process(orders);

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 1),
                result
        );

        var first = repository.findById(
                new ProductionOrderId("PO-1001")
        ).orElseThrow();

        var third = repository.findById(
                new ProductionOrderId("PO-1003")
        ).orElseThrow();

        assertEquals(10, first.quantity());
        assertEquals(20, third.quantity());

        assertTrue(
                repository.findById(
                        new ProductionOrderId("PO-1002")
                ).isEmpty()
        );

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldReplayBatchWithoutCreatingDuplicateOrders() {
        var orders = batch();

        var firstResult = processor.process(orders);

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 1),
                firstResult
        );

        var secondResult = processor.process(orders);

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 2, 0, 1),
                secondResult
        );

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldPreserveCommittedOrdersAndRecoverAfterBatchFailure() {
        var orders = List.of(
                dto("PO-1001", 10),
                dto("PO-1002", 15),
                dto("PO-1003", 20)
        );

        jdbcClient.sql("""
            ALTER TABLE production_orders
            ADD CONSTRAINT test_reject_order
            CHECK (id <> 'PO-1002')
            """)
                .update();

        try {
            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> processor.process(orders)
            );

            assertTrue(
                    repository.findById(
                            new ProductionOrderId("PO-1001")
                    ).isPresent()
            );

            assertTrue(
                    repository.findById(
                            new ProductionOrderId("PO-1002")
                    ).isEmpty()
            );

            assertTrue(
                    repository.findById(
                            new ProductionOrderId("PO-1003")
                    ).isEmpty()
            );

            assertEquals(1L, countOrders());

        } finally {
            jdbcClient.sql("""
                ALTER TABLE production_orders
                DROP CONSTRAINT test_reject_order
                """)
                    .update();
        }

        var replayResult = processor.process(orders);

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 1, 0, 0),
                replayResult
        );

        assertEquals(3L, countOrders());

        assertTrue(
                repository.findById(
                        new ProductionOrderId("PO-1002")
                ).isPresent()
        );

        assertTrue(
                repository.findById(
                        new ProductionOrderId("PO-1003")
                ).isPresent()
        );
    }

    private List<ManufacturingOrderDto> batch() {
        return List.of(
                dto("PO-1001", 10),
                dto("PO-1002", -5),
                dto("PO-1003", 20)
        );
    }

    private ManufacturingOrderDto dto(
            String orderNumber,
            int quantity
    ) {
        return new ManufacturingOrderDtoBuilder()
                .orderNumber(orderNumber)
                .units(quantity)
                .urgency("NORMAL")
                .state("PLANNED")
                .lastModified("2026-12-08T10:00:00Z")
                .build();
    }

    private long countOrders() {
        return jdbcClient.sql("""
                SELECT COUNT(*)
                FROM production_orders
                """)
                .query(Long.class)
                .single();
    }
}