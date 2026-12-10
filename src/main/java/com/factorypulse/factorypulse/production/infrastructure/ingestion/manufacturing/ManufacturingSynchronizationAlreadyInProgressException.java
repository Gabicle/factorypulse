package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

public final class ManufacturingSynchronizationAlreadyInProgressException
        extends RuntimeException {

    public ManufacturingSynchronizationAlreadyInProgressException() {
        super("Manufacturing synchronization is already in progress");
    }
}