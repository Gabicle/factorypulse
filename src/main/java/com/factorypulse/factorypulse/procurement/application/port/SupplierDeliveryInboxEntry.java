package com.factorypulse.factorypulse.procurement.application.port;

import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record SupplierDeliveryInboxEntry(
        SupplierDeliveryEvent event,
        Optional<SupplierDeliveryWriteOutcome> outcome,
        Instant recordedAt
) {

    public SupplierDeliveryInboxEntry {
        Objects.requireNonNull(event);
        Objects.requireNonNull(outcome);
        Objects.requireNonNull(recordedAt);
    }

    public boolean isPending() {
        return outcome.isEmpty();
    }
}