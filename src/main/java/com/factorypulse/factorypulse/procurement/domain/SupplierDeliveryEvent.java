package com.factorypulse.factorypulse.procurement.domain;

import java.util.Objects;
import java.util.UUID;

public record SupplierDeliveryEvent(
        UUID eventId,
        SupplierDeliveryEstimate estimate
) {

    public SupplierDeliveryEvent {
        Objects.requireNonNull(eventId);
        Objects.requireNonNull(estimate);
    }
}