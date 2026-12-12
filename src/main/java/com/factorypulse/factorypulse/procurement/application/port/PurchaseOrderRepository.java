package com.factorypulse.factorypulse.procurement.application.port;

import com.factorypulse.factorypulse.procurement.domain.PurchaseOrder;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository {

    Optional<PurchaseOrder> findById(PurchaseOrderId id);

    List<PurchaseOrder> findByComponentId(ComponentId componentId);

    PurchaseOrderWriteOutcome applySnapshot(PurchaseOrder order);
}