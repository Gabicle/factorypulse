package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderWriteOutcome;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrder;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderStatus;
import com.factorypulse.factorypulse.procurement.domain.SupplierId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcPurchaseOrderRepository
        implements PurchaseOrderRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id,
                   supplier_id,
                   component_id,
                   ordered_quantity,
                   received_quantity,
                   expected_delivery_date,
                   status,
                   source_version,
                   source_updated_at
            FROM purchase_orders
            """;

    private final JdbcClient jdbcClient;

    public JdbcPurchaseOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    public Optional<PurchaseOrder> findById(PurchaseOrderId id) {
        Objects.requireNonNull(id, "Purchase order ID must not be null");

        return jdbcClient.sql(SELECT_COLUMNS + """
                        WHERE id = :id
                        """)
                .param("id", id.value())
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public List<PurchaseOrder> findByComponentId(
            ComponentId componentId
    ) {
        Objects.requireNonNull(componentId, "Component ID must not be null");

        return List.copyOf(
                jdbcClient.sql(SELECT_COLUMNS + """
                                WHERE component_id = :componentId
                                ORDER BY expected_delivery_date, id
                                """)
                        .param("componentId", componentId.value())
                        .query((rs, rowNum) -> mapRow(rs))
                        .list()
        );
    }

    @Override
    @Transactional
    public PurchaseOrderWriteOutcome applySnapshot(PurchaseOrder order) {
        Objects.requireNonNull(order, "Purchase order must not be null");

        if (order.sourceUpdatedAt().getNano() % 1_000 != 0) {
            throw new IllegalArgumentException(
                    "Source timestamp must have microsecond precision or less"
            );
        }

        if (upsertIfNewer(order)) {
            return PurchaseOrderWriteOutcome.APPLIED;
        }

        var existing = findById(order.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Purchase order missing after rejected upsert"
                ));

        if (existing.sourceVersion() > order.sourceVersion()) {
            return PurchaseOrderWriteOutcome.STALE;
        }

        if (existing.equals(order)) {
            return PurchaseOrderWriteOutcome.DUPLICATE;
        }

        return PurchaseOrderWriteOutcome.CONFLICT;
    }

    private boolean upsertIfNewer(PurchaseOrder order) {
        int affectedRows = jdbcClient.sql("""
                        INSERT INTO purchase_orders (
                            id,
                            supplier_id,
                            component_id,
                            ordered_quantity,
                            received_quantity,
                            expected_delivery_date,
                            status,
                            source_version,
                            source_updated_at
                        )
                        VALUES (
                            :id,
                            :supplierId,
                            :componentId,
                            :orderedQuantity,
                            :receivedQuantity,
                            :expectedDeliveryDate,
                            :status,
                            :sourceVersion,
                            :sourceUpdatedAt
                        )
                        ON CONFLICT (id)
                        DO UPDATE SET
                            supplier_id = EXCLUDED.supplier_id,
                            component_id = EXCLUDED.component_id,
                            ordered_quantity = EXCLUDED.ordered_quantity,
                            received_quantity = EXCLUDED.received_quantity,
                            expected_delivery_date = EXCLUDED.expected_delivery_date,
                            status = EXCLUDED.status,
                            source_version = EXCLUDED.source_version,
                            source_updated_at = EXCLUDED.source_updated_at
                        WHERE EXCLUDED.source_version >
                              purchase_orders.source_version
                        """)
                .param("id", order.id().value())
                .param("supplierId", order.supplierId().value())
                .param("componentId", order.componentId().value())
                .param("orderedQuantity", order.orderedQuantity())
                .param("receivedQuantity", order.receivedQuantity())
                .param("expectedDeliveryDate", order.expectedDeliveryDate())
                .param("status", order.status().name())
                .param("sourceVersion", order.sourceVersion())
                .param(
                        "sourceUpdatedAt",
                        order.sourceUpdatedAt().atOffset(ZoneOffset.UTC)
                )
                .update();

        return affectedRows == 1;
    }

    private PurchaseOrder mapRow(ResultSet rs) throws SQLException {
        return new PurchaseOrder(
                new PurchaseOrderId(rs.getString("id")),
                new SupplierId(rs.getString("supplier_id")),
                new ComponentId(rs.getString("component_id")),
                rs.getLong("ordered_quantity"),
                rs.getLong("received_quantity"),
                rs.getObject("expected_delivery_date", LocalDate.class),
                PurchaseOrderStatus.valueOf(rs.getString("status")),
                rs.getLong("source_version"),
                rs.getObject("source_updated_at", OffsetDateTime.class).toInstant()
        );
    }
}