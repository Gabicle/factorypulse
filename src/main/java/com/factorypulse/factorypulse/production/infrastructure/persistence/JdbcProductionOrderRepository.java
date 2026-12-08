package com.factorypulse.factorypulse.production.infrastructure.persistence;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.domain.ProductionOrderStatus;
import com.factorypulse.factorypulse.production.domain.Priority;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcProductionOrderRepository
        implements ProductionOrderRepository {

    private final JdbcClient jdbcClient;

    public JdbcProductionOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<ProductionOrder> findById(ProductionOrderId id) {
        Objects.requireNonNull(id, "id must not be null");

        return jdbcClient.sql("""
                SELECT id,
                       product_id,
                       quantity,
                       planned_start_date,
                       priority,
                       status,
                       source_version,
                       source_updated_at
                FROM production_orders
                WHERE id = :id
                """)
                .param("id", id.value())
                .query((rs, rowNum) -> new ProductionOrder(
                        new ProductionOrderId(rs.getString("id")),
                        new ProductId(rs.getString("product_id")),
                        rs.getInt("quantity"),
                        rs.getObject("planned_start_date", LocalDate.class),
                        Priority.valueOf(rs.getString("priority")),
                        ProductionOrderStatus.valueOf(rs.getString("status")),
                        rs.getLong("source_version"),
                        rs.getObject("source_updated_at", OffsetDateTime.class)
                                .toInstant()
                ))
                .optional();
    }
}