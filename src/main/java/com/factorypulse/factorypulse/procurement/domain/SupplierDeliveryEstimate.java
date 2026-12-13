package com.factorypulse.factorypulse.procurement.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record SupplierDeliveryEstimate(
        PurchaseOrderId purchaseOrderId,
        SupplierId supplierId,
        LocalDate expectedDeliveryDate,
        long supplierRevision,
        Instant occurredAt
) {

    public SupplierDeliveryEstimate {
        Objects.requireNonNull(purchaseOrderId);
        Objects.requireNonNull(supplierId);
        Objects.requireNonNull(expectedDeliveryDate);
        Objects.requireNonNull(occurredAt);

        if (supplierRevision <= 0) {
            throw new IllegalArgumentException(
                    "Supplier revision must be positive"
            );
        }
    }
}