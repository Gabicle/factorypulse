package com.factorypulse.factorypulse.production.application.port;

import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;

import java.util.Optional;

public interface ProductionOrderRepository {

    Optional<ProductionOrder> findById(ProductionOrderId id);

    ProductionOrderWriteOutcome applySnapshot(ProductionOrder order);

}