package com.factorypulse.factorypulse.inventory.application.port;

import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.util.Optional;

public interface InventoryRepository {

    Optional<InventorySnapshot> findByComponentId(ComponentId componentId);

    InventoryWriteOutcome applySnapshot(InventorySnapshot snapshot);
}