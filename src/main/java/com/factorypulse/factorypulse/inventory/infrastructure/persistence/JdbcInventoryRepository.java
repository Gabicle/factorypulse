package com.factorypulse.factorypulse.inventory.infrastructure.persistence;

import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.application.port.InventoryWriteOutcome;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcInventoryRepository implements InventoryRepository {

    private final JdbcClient jdbcClient;

    public JdbcInventoryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    public Optional<InventorySnapshot> findByComponentId(
            ComponentId componentId
    ) {
        Objects.requireNonNull(componentId, "Component ID must not be null");

        return jdbcClient.sql("""
                        SELECT component_id,
                               on_hand_quantity,
                               reserved_quantity,
                               rejected_quantity,
                               source_version,
                               source_updated_at
                        FROM inventory_snapshots
                        WHERE component_id = :componentId
                        """)
                .param("componentId", componentId.value())
                .query((rs, rowNum) -> new InventorySnapshot(
                        new ComponentId(rs.getString("component_id")),
                        rs.getLong("on_hand_quantity"),
                        rs.getLong("reserved_quantity"),
                        rs.getLong("rejected_quantity"),
                        rs.getLong("source_version"),
                        rs.getObject("source_updated_at", OffsetDateTime.class)
                                .toInstant()
                ))
                .optional();
    }

    @Override
    @Transactional
    public InventoryWriteOutcome applySnapshot(
            InventorySnapshot snapshot
    ) {
        Objects.requireNonNull(snapshot, "Snapshot must not be null");

        if (snapshot.sourceUpdatedAt().getNano() % 1_000 != 0) {
            throw new IllegalArgumentException(
                    "Source timestamp must have microsecond precision or less"
            );
        }

        if (upsertIfNewer(snapshot)) {
            return InventoryWriteOutcome.APPLIED;
        }

        var existing = findByComponentId(snapshot.componentId())
                .orElseThrow(() -> new IllegalStateException(
                        "Inventory snapshot missing after rejected upsert"
                ));

        if (existing.sourceVersion() > snapshot.sourceVersion()) {
            return InventoryWriteOutcome.STALE;
        }

        if (existing.equals(snapshot)) {
            return InventoryWriteOutcome.DUPLICATE;
        }

        return InventoryWriteOutcome.CONFLICT;
    }

    private boolean upsertIfNewer(InventorySnapshot snapshot) {
        int affectedRows = jdbcClient.sql("""
                        INSERT INTO inventory_snapshots (
                            component_id,
                            on_hand_quantity,
                            reserved_quantity,
                            rejected_quantity,
                            source_version,
                            source_updated_at
                        )
                        VALUES (
                            :componentId,
                            :onHandQuantity,
                            :reservedQuantity,
                            :rejectedQuantity,
                            :sourceVersion,
                            :sourceUpdatedAt
                        )
                        ON CONFLICT (component_id)
                        DO UPDATE SET
                            on_hand_quantity = EXCLUDED.on_hand_quantity,
                            reserved_quantity = EXCLUDED.reserved_quantity,
                            rejected_quantity = EXCLUDED.rejected_quantity,
                            source_version = EXCLUDED.source_version,
                            source_updated_at = EXCLUDED.source_updated_at
                        WHERE EXCLUDED.source_version >
                              inventory_snapshots.source_version
                        """)
                .param("componentId", snapshot.componentId().value())
                .param("onHandQuantity", snapshot.onHandQuantity())
                .param("reservedQuantity", snapshot.reservedQuantity())
                .param("rejectedQuantity", snapshot.rejectedQuantity())
                .param("sourceVersion", snapshot.sourceVersion())
                .param(
                        "sourceUpdatedAt",
                        snapshot.sourceUpdatedAt().atOffset(ZoneOffset.UTC)
                )
                .update();

        return affectedRows == 1;
    }
}