package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding;

public final class InventoryCsvDecodingException
        extends IllegalArgumentException {

    public InventoryCsvDecodingException(String message) {
        super(message);
    }

    public InventoryCsvDecodingException(
            String message,
            Throwable cause
    ) {
        super(message, cause);
    }
}