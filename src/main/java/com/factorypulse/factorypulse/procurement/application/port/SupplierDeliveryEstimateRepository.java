package com.factorypulse.factorypulse.procurement.application.port;

import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEstimate;
import com.factorypulse.factorypulse.procurement.domain.SupplierId;

import java.util.Optional;

public interface SupplierDeliveryEstimateRepository {

    Optional<SupplierDeliveryEstimate> findByPurchaseOrderAndSupplier(
            PurchaseOrderId purchaseOrderId,
            SupplierId supplierId
    );

    SupplierDeliveryWriteOutcome applySnapshot(
            SupplierDeliveryEstimate estimate
    );
}