package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.domain.*;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ManufacturingOrderMapperTest {

    private final ManufacturingOrderMapper mapper =
            new ManufacturingOrderMapper();

    @Test
    void shouldMapValidManufacturingOrder() {
        var dto = new ManufacturingOrderDtoBuilder().build();

        var result = mapper.map(dto);

        var expected = new ProductionOrder(
                new ProductionOrderId("PO-1042"),
                new ProductId("ENGINE-X100"),
                5,
                LocalDate.of(2027, 1, 15),
                Priority.HIGH,
                ProductionOrderStatus.PLANNED,
                1L,
                Instant.parse("2026-12-09T14:00:00Z")
        );

        assertEquals(expected, result);
    }

    @Test
    void shouldNormalizeIdentifiersAndEnumValues() {
        var dto = new ManufacturingOrderDtoBuilder()
                .orderNumber("  PO-1042  ")
                .productCode("  ENGINE-X100  ")
                .urgency("  HiGh  ")
                .state("  planned  ")
                .build();

        var result = mapper.map(dto);

        assertEquals("PO-1042", result.id().value());
        assertEquals("ENGINE-X100", result.productId().value());
        assertEquals(Priority.HIGH, result.priority());
        assertEquals(ProductionOrderStatus.PLANNED, result.status());
    }

    @Test
    void shouldRejectMissingQuantity() {
        var dto = new ManufacturingOrderDtoBuilder()
                .units(null)
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectMissingRevision() {
        var dto = new ManufacturingOrderDtoBuilder()
                .revision(null)
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectInvalidDateFormat() {
        var dto = new ManufacturingOrderDtoBuilder()
                .scheduledStart("15/01/2027")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectInvalidTimestamp() {
        var dto = new ManufacturingOrderDtoBuilder()
                .lastModified("not-a-timestamp")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectUnknownPriority() {
        var dto = new ManufacturingOrderDtoBuilder()
                .urgency("URGENT")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectUnknownStatus() {
        var dto = new ManufacturingOrderDtoBuilder()
                .state("UNKNOWN")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveQuantity(int quantity) {
        var dto = new ManufacturingOrderDtoBuilder()
                .units(quantity)
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveRevision(long revision) {
        var dto = new ManufacturingOrderDtoBuilder()
                .revision(revision)
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectBlankOrderNumber() {
        var dto = new ManufacturingOrderDtoBuilder()
                .orderNumber(" ")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldRejectBlankProductCode() {
        var dto = new ManufacturingOrderDtoBuilder()
                .productCode(" ")
                .build();

        assertThrows(IllegalArgumentException.class,
                () -> mapper.map(dto));
    }

    @Test
    void shouldNormalizeTimestampToMicroseconds() {
        var dto = new ManufacturingOrderDtoBuilder()
                .lastModified("2026-12-09T14:00:00.123456789Z")
                .build();

        var result = mapper.map(dto);

        assertEquals(
                Instant.parse("2026-12-09T14:00:00.123456Z"),
                result.sourceUpdatedAt()
        );
    }

    @Test
    void shouldRejectNullDto() {
        assertThrows(NullPointerException.class,
                () -> mapper.map(null));
    }
}