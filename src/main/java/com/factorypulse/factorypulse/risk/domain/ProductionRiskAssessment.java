package com.factorypulse.factorypulse.risk.domain;

import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.util.List;

public record ProductionRiskAssessment(ProductionOrderId orderId, Status status, List<Material> materials) {

    public ProductionRiskAssessment {
        materials = List.copyOf(materials);
    }

    public enum Status {
        ON_TRACK, AT_RISK, BLOCKED, INSUFFICIENT_DATA
    }

    public record Material(ComponentId componentId, long required, Long available,
                           long expectedByStart, long shortage, boolean competingDemand,
                           boolean overdueSupply) {
    }
}
