package com.factorypulse.factorypulse.procurement.application.port;

public enum PurchaseOrderWriteOutcome {
    APPLIED,
    STALE,
    DUPLICATE,
    CONFLICT
}