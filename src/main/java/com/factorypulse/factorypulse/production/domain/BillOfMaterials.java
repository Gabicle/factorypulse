package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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
}