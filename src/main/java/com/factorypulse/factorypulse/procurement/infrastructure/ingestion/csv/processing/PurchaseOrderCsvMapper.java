package com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.processing;

import com.factorypulse.factorypulse.procurement.domain.*;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvRow;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;

@Component
public final class PurchaseOrderCsvMapper {

    public PurchaseOrder map(CsvRow row) {
        Objects.requireNonNull(row, "CSV row must not be null");

        var fields = row.fields();

        if (fields.size() != 9) {
            throw new IllegalArgumentException(
                    "Purchase order record must contain exactly nine fields"
            );
        }

        return new PurchaseOrder(
                new PurchaseOrderId(fields.get(0)),
                new SupplierId(fields.get(1)),
                new ComponentId(fields.get(2)),
                parseLong(fields.get(3), "ordered_quantity"),
                parseLong(fields.get(4), "received_quantity"),
                parseDate(fields.get(5)),
                parseStatus(fields.get(6)),
                parseLong(fields.get(7), "source_version"),
                parseTimestamp(fields.get(8))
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

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value.strip());

        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    "expected_delivery_date must be a valid date",
                    exception
            );
        }
    }

    private PurchaseOrderStatus parseStatus(String value) {
        try {
            return PurchaseOrderStatus.valueOf(
                    value.strip().toUpperCase(Locale.ROOT)
            );

        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Invalid purchase order status",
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