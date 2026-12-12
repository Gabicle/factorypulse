package com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.processing;

import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding.InventoryCsvRow;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Component
public final class InventoryCsvMapper {

    public InventorySnapshot map(InventoryCsvRow row) {
        Objects.requireNonNull(row, "CSV row must not be null");

        var fields = row.fields();

        if (fields.size() != 6) {
            throw new IllegalArgumentException(
                    "Inventory record must contain exactly six fields"
            );
        }

        return new InventorySnapshot(
                new ComponentId(fields.get(0)),
                parseLong(fields.get(1), "on_hand_quantity"),
                parseLong(fields.get(2), "reserved_quantity"),
                parseLong(fields.get(3), "rejected_quantity"),
                parseLong(fields.get(4), "source_version"),
                parseTimestamp(fields.get(5))
        );
    }

    private long parseLong(String value, String fieldName) {
        try {
            return Long.parseLong(value.strip());

        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    fieldName + " must be a valid integer",
                    exception
            );
        }
    }

    private Instant parseTimestamp(String value) {
        try {
            return Instant.parse(value.strip())
                    .truncatedTo(ChronoUnit.MICROS);

        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    "source_updated_at must be a valid timestamp",
                    exception
            );
        }
    }
}