package com.factorypulse.factorypulse.production.infrastructure.persistence;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.domain.ProductionOrderStatus;
import com.factorypulse.factorypulse.production.domain.Priority;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcProductionOrderRepository
        implements ProductionOrderRepository {

    private static final String SELECT_COLUMNS = """
                SELECT id,
                       product_id,
                       quantity,
                       planned_start_date,
                       priority,
                       status,
                       source_version,
                       source_updated_at
                FROM production_orders
                """;

    private final JdbcClient jdbcClient;

    public JdbcProductionOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<ProductionOrder> findById(ProductionOrderId id) {
        Objects.requireNonNull(id, "id must not be null");

        return jdbcClient.sql(SELECT_COLUMNS + " WHERE id = :id")
                .param("id", id.value())
                .query((row, index) -> mapRow(row))
                .optional();
    }

    @Override
    public List<ProductionOrder> findPlanned() {
        return jdbcClient.sql(SELECT_COLUMNS + " WHERE status = 'PLANNED'")
                .query((row, index) -> mapRow(row))
                .list();
    }

    private ProductionOrder mapRow(ResultSet row) throws SQLException {
        return new ProductionOrder(
                new ProductionOrderId(row.getString("id")),
                new ProductId(row.getString("product_id")),
                row.getInt("quantity"),
                row.getObject("planned_start_date", LocalDate.class),
                Priority.valueOf(row.getString("priority")),
                ProductionOrderStatus.valueOf(row.getString("status")),
                row.getLong("source_version"),
                row.getObject("source_updated_at", OffsetDateTime.class).toInstant()
        );
    }

    @Override
    @Transactional
    public ProductionOrderWriteOutcome applySnapshot(ProductionOrder order) {
        Objects.requireNonNull(order, "order must not be null");

        if (order.sourceUpdatedAt().getNano() % 1_000 != 0) {
            throw new IllegalArgumentException(
                    "Source timestamp must have microsecond precision or less"
            );
        }

        if (upsertIfNewer(order)) {
            return ProductionOrderWriteOutcome.APPLIED;
        }

        var existing = findById(order.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Production order missing after rejected upsert"
                ));

        if (existing.sourceVersion() > order.sourceVersion()) {
            return ProductionOrderWriteOutcome.STALE;
        }

        if (existing.equals(order)) {
            return ProductionOrderWriteOutcome.DUPLICATE;
        }

        return ProductionOrderWriteOutcome.CONFLICT;
    }

    private boolean upsertIfNewer(ProductionOrder order) {
        Objects.requireNonNull(order, "order must not be null");

        int affectedRows = jdbcClient.sql("""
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
                :id,
                :productId,
                :quantity,
                :plannedStartDate,
                :priority,
                :status,
                :sourceVersion,
                :sourceUpdatedAt
            )
            ON CONFLICT (id)
            DO UPDATE SET
                product_id = EXCLUDED.product_id,
                quantity = EXCLUDED.quantity,
                planned_start_date = EXCLUDED.planned_start_date,
                priority = EXCLUDED.priority,
                status = EXCLUDED.status,
                source_version = EXCLUDED.source_version,
                source_updated_at = EXCLUDED.source_updated_at
            WHERE EXCLUDED.source_version >
                  production_orders.source_version
            """)
                .param("id", order.id().value())
                .param("productId", order.productId().value())
                .param("quantity", order.quantity())
                .param("plannedStartDate", order.plannedStartDate())
                .param("priority", order.priority().name())
                .param("status", order.status().name())
                .param("sourceVersion", order.sourceVersion())
                .param("sourceUpdatedAt",
                        order.sourceUpdatedAt().atOffset(ZoneOffset.UTC))
                .update();

        return affectedRows == 1;
    }
}