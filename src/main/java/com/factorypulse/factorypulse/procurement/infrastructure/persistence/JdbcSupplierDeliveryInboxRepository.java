package com.factorypulse.factorypulse.procurement.infrastructure.persistence;

import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxEntry;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEstimate;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;
import com.factorypulse.factorypulse.procurement.domain.SupplierId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcSupplierDeliveryInboxRepository
        implements SupplierDeliveryInboxRepository {

    private final JdbcClient jdbcClient;

    public JdbcSupplierDeliveryInboxRepository(
            JdbcClient jdbcClient
    ) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean registerIfAbsent(
            SupplierDeliveryEvent event
    ) {
        Objects.requireNonNull(event);

        var estimate = event.estimate();

        if (estimate.occurredAt().getNano() % 1_000 != 0) {
            throw new IllegalArgumentException(
                    "Source timestamp must have microsecond precision or less"
            );
        }

        int affectedRows = jdbcClient.sql("""
                        INSERT INTO supplier_delivery_inbox (
                            event_id,
                            purchase_order_id,
                            supplier_id,
                            expected_delivery_date,
                            supplier_revision,
                            occurred_at
                        )
                        VALUES (
                            :eventId,
                            :purchaseOrderId,
                            :supplierId,
                            :expectedDeliveryDate,
                            :supplierRevision,
                            :occurredAt
                        )
                        ON CONFLICT (event_id)
                        DO NOTHING
                        """)
                .param("eventId", event.eventId())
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

    @Override
    public Optional<SupplierDeliveryInboxEntry> findById(
            UUID eventId
    ) {
        Objects.requireNonNull(eventId);

        return jdbcClient.sql("""
                        SELECT event_id,
                               purchase_order_id,
                               supplier_id,
                               expected_delivery_date,
                               supplier_revision,
                               occurred_at,
                               outcome,
                               recorded_at
                        FROM supplier_delivery_inbox
                        WHERE event_id = :eventId
                        """)
                .param("eventId", eventId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markProcessed(
            UUID eventId,
            SupplierDeliveryWriteOutcome outcome
    ) {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(outcome);

        int affectedRows = jdbcClient.sql("""
                        UPDATE supplier_delivery_inbox
                        SET outcome = :outcome
                        WHERE event_id = :eventId
                          AND outcome = 'PENDING'
                        """)
                .param("eventId", eventId)
                .param("outcome", outcome.name())
                .update();

        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Expected one pending inbox event: " + eventId
            );
        }
    }

    private SupplierDeliveryInboxEntry mapRow(
            ResultSet rs
    ) throws SQLException {

        var estimate = new SupplierDeliveryEstimate(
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
        );

        var event = new SupplierDeliveryEvent(
                rs.getObject("event_id", UUID.class),
                estimate
        );

        String storedOutcome = rs.getString("outcome");

        Optional<SupplierDeliveryWriteOutcome> outcome =
                "PENDING".equals(storedOutcome)
                        ? Optional.empty()
                        : Optional.of(
                        SupplierDeliveryWriteOutcome.valueOf(
                                storedOutcome
                        )
                );

        return new SupplierDeliveryInboxEntry(
                event,
                outcome,
                rs.getObject("recorded_at", OffsetDateTime.class)
                        .toInstant()
        );
    }
}