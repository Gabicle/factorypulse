package com.factorypulse.factorypulse.production.application.port;

import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.util.Optional;

public interface BillOfMaterialsRepository {
    Optional<BillOfMaterials> findByProductId(ProductId productId);

    void replace(BillOfMaterials billOfMaterials);
}
