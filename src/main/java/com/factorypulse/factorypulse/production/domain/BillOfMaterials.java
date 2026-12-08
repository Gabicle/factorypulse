package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.util.*;

public record BillOfMaterials(
        ProductId productId,
        List<BomLine> lines
) {

    public BillOfMaterials {
        Objects.requireNonNull(productId, "productId must not be null");

        lines = List.copyOf(lines);

        if (lines.isEmpty()) {
            throw new IllegalArgumentException(
                    "Bill of materials must contain at least one line"
            );
        }

        Set<ComponentId> componentIds = new HashSet<>();

        for (BomLine line : lines) {
            if (!componentIds.add(line.componentId())) {
                throw new IllegalArgumentException(
                        "Duplicate component: " + line.componentId().value()
                );
            }
        }
    }

    public Map<ComponentId, Long> materialRequirements(
            int productionQuantity
    ) {
        if (productionQuantity <= 0) {
            throw new IllegalArgumentException(
                    "Production quantity must be positive"
            );
        }

        Map<ComponentId, Long> requirements = new HashMap<>();

        for (BomLine line : lines) {
            requirements.put(
                    line.componentId(),
                    line.requiredQuantity(productionQuantity)
            );
        }

        return Map.copyOf(requirements);
    }
}