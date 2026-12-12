package com.factorypulse.factorypulse.inventory.application.port;

public enum InventoryWriteOutcome {
    APPLIED,
    STALE,
    DUPLICATE,
    CONFLICT
}