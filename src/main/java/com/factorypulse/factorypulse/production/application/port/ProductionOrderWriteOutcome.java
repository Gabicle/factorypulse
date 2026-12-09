package com.factorypulse.factorypulse.production.application.port;

public enum ProductionOrderWriteOutcome {
    APPLIED,
    STALE,
    DUPLICATE,
    CONFLICT
}