package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding;

import java.util.List;

public record InventoryCsvRow(
        long recordNumber,
        List<String> fields
) {

    public InventoryCsvRow {
        fields = List.copyOf(fields);
    }
}