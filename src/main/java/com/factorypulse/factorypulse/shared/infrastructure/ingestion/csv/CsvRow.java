package com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv;

import java.util.List;

public record CsvRow(
        long recordNumber,
        List<String> fields
) {

    public CsvRow {
        fields = List.copyOf(fields);
    }
}