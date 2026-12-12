package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;


import com.factorypulse.factorypulse.production.domain.Priority;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.domain.ProductionOrderStatus;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;

@Component
public final class ManufacturingOrderMapper {

    public ProductionOrder map(ManufacturingOrderDto dto) {
        Objects.requireNonNull(dto, "dto must not be null");

        try {
            return new ProductionOrder(
                    new ProductionOrderId(dto.orderNumber()),
                    new ProductId(dto.productCode()),
                    requireField(dto.units(), "units"),
                    LocalDate.parse(requireText(
                            dto.scheduledStart(), "scheduled_start"
                    )),
                    Priority.valueOf(requireText(
                            dto.urgency(), "urgency"
                    ).toUpperCase(Locale.ROOT)),
                    ProductionOrderStatus.valueOf(requireText(
                            dto.state(), "state"
                    ).toUpperCase(Locale.ROOT)),
                    requireField(dto.revision(), "revision"),
                    Instant.parse(requireText(
                            dto.lastModified(), "last_modified"
                    )).truncatedTo(ChronoUnit.MICROS)
            );
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                    "Invalid manufacturing order date or timestamp",
                    exception
            );
        }
    }

    private static <T> T requireField(T value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException(
                    fieldName + " must not be null"
            );
        }

        return value;
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " must not be null or blank"
            );
        }

        return value.strip();
    }
}