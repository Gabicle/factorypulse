package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding;

import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDecodingException;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDocumentDecoder;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public final class InventoryCsvDecoder {

    private static final List<String> EXPECTED_HEADERS = List.of(
            "component_id",
            "on_hand_quantity",
            "reserved_quantity",
            "rejected_quantity",
            "source_version",
            "source_updated_at"
    );

    public List<InventoryCsvRow> decode(String payload) {
        try {
            return CsvDocumentDecoder.decode(
                            payload,
                            EXPECTED_HEADERS,
                            "inventory"
                    )
                    .stream()
                    .map(row -> new InventoryCsvRow(
                            row.recordNumber(),
                            row.fields()
                    ))
                    .toList();

        } catch (CsvDecodingException exception) {
            throw new InventoryCsvDecodingException(
                    exception.getMessage(),
                    exception
            );
        }
    }
}