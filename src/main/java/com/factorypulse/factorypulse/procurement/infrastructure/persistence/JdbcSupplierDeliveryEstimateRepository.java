package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryEstimateRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEstimate;
import com.factorypulse.factorypulse.procurement.domain.SupplierId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcSupplierDeliveryEstimateRepository
        implements SupplierDeliveryEstimateRepository {

    private final JdbcClient jdbcClient;

    public JdbcSupplierDeliveryEstimateRepository(
            JdbcClient jdbcClient
    ) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    public Optional<SupplierDeliveryEstimate>
    findByPurchaseOrderAndSupplier(
            PurchaseOrderId purchaseOrderId,
            SupplierId supplierId
    ) {

        Objects.requireNonNull(purchaseOrderId);
        Objects.requireNonNull(supplierId);

        return jdbcClient.sql("""
                        SELECT purchase_order_id,
                               supplier_id,
                               expected_delivery_date,
                               supplier_revision,
                               occurred_at
                        FROM supplier_delivery_estimates
                        WHERE purchase_order_id = :purchaseOrderId
                          AND supplier_id = :supplierId
                        """)
                .param("purchaseOrderId", purchaseOrderId.value())
                .param("supplierId", supplierId.value())
                .query((rs, rowNum) -> new SupplierDeliveryEstimate(
                        new PurchaseOrderId(
                                rs.getString("purchase_order_id")
                        ),
                        new SupplierId(
                                rs.getString("supplier_id")
                        ),
                        rs.getObject(
                                "expected_delivery_date",
                                LocalDate.class
                        ),
                        rs.getLong("supplier_revision"),
                        rs.getObject(
                                "occurred_at",
                                OffsetDateTime.class
                        ).toInstant()
                ))
                .optional();
    }

    @Override
    @Transactional
    public SupplierDeliveryWriteOutcome applySnapshot(
            SupplierDeliveryEstimate estimate
    ) {
        Objects.requireNonNull(estimate);

        if (estimate.occurredAt().getNano() % 1_000 != 0) {
            throw new IllegalArgumentException(
                    "Source timestamp must have microsecond precision or less"
            );
        }

        if (upsertIfNewer(estimate)) {
            return SupplierDeliveryWriteOutcome.APPLIED;
        }

        var existing = findByPurchaseOrderAndSupplier(
                estimate.purchaseOrderId(),
                estimate.supplierId()
        ).orElseThrow(() -> new IllegalStateException(
                "Supplier estimate missing after rejected upsert"
        ));

        if (existing.supplierRevision() > estimate.supplierRevision()) {
            return SupplierDeliveryWriteOutcome.STALE;
        }

        if (existing.equals(estimate)) {
            return SupplierDeliveryWriteOutcome.DUPLICATE;
        }

        return SupplierDeliveryWriteOutcome.CONFLICT;
    }

    private boolean upsertIfNewer(
            SupplierDeliveryEstimate estimate
    ) {
        int affectedRows = jdbcClient.sql("""
                        INSERT INTO supplier_delivery_estimates (
                            purchase_order_id,
                            supplier_id,
                            expected_delivery_date,
                            supplier_revision,
                            occurred_at
                        )
                        VALUES (
                            :purchaseOrderId,
                            :supplierId,
                            :expectedDeliveryDate,
                            :supplierRevision,
                            :occurredAt
                        )
                        ON CONFLICT (purchase_order_id, supplier_id)
                        DO UPDATE SET
                            expected_delivery_date =
                                EXCLUDED.expected_delivery_date,
                            supplier_revision =
                                EXCLUDED.supplier_revision,
                            occurred_at =
                                EXCLUDED.occurred_at
                        WHERE EXCLUDED.supplier_revision >
                              supplier_delivery_estimates.supplier_revision
                        """)
                .param(
                        "purchaseOrderId",
                        estimate.purchaseOrderId().value()
                )
                .param("supplierId", estimate.supplierId().value())
                .param(
                        "expectedDeliveryDate",
                        estimate.expectedDeliveryDate()
                )
                .param("supplierRevision", estimate.supplierRevision())
                .param(
                        "occurredAt",
                        estimate.occurredAt().atOffset(ZoneOffset.UTC)
                )
                .update();

        return affectedRows == 1;
    }
}