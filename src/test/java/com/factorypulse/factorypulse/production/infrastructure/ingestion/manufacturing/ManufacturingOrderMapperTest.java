package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.domain.*;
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
        var result = mapper.map(new Fixture().build());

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
        var fixture = new Fixture();

        fixture.orderNumber = "  PO-1042  ";
        fixture.productCode = "  ENGINE-X100  ";
        fixture.urgency = "  HiGh  ";
        fixture.state = "  planned  ";

        var result = mapper.map(fixture.build());

        assertEquals("PO-1042", result.id().value());
        assertEquals("ENGINE-X100", result.productId().value());
        assertEquals(Priority.HIGH, result.priority());
        assertEquals(ProductionOrderStatus.PLANNED, result.status());
    }

    @Test
    void shouldRejectMissingQuantity() {
        var fixture = new Fixture();
        fixture.units = null;

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectMissingRevision() {
        var fixture = new Fixture();
        fixture.revision = null;

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectInvalidDateFormat() {
        var fixture = new Fixture();
        fixture.scheduledStart = "15/01/2027";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectInvalidTimestamp() {
        var fixture = new Fixture();
        fixture.lastModified = "not-a-timestamp";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectUnknownPriority() {
        var fixture = new Fixture();
        fixture.urgency = "URGENT";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectUnknownStatus() {
        var fixture = new Fixture();
        fixture.state = "UNKNOWN";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveQuantity(int quantity) {
        var fixture = new Fixture();
        fixture.units = quantity;

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveRevision(long revision) {
        var fixture = new Fixture();
        fixture.revision = revision;

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectBlankOrderNumber() {
        var fixture = new Fixture();
        fixture.orderNumber = " ";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldRejectBlankProductCode() {
        var fixture = new Fixture();
        fixture.productCode = " ";

        assertThrows(IllegalArgumentException.class, () ->
                mapper.map(fixture.build())
        );
    }

    @Test
    void shouldNormalizeTimestampToMicroseconds() {
        var fixture = new Fixture();
        fixture.lastModified = "2026-12-09T14:00:00.123456789Z";

        var result = mapper.map(fixture.build());

        assertEquals(
                Instant.parse("2026-12-09T14:00:00.123456Z"),
                result.sourceUpdatedAt()
        );
    }

    @Test
    void shouldRejectNullDto() {
        assertThrows(NullPointerException.class, () ->
                mapper.map(null)
        );
    }

    private static final class Fixture {

        private String orderNumber = "PO-1042";
        private String productCode = "ENGINE-X100";
        private Integer units = 5;
        private String scheduledStart = "2027-01-15";
        private String urgency = "high";
        private String state = "planned";
        private Long revision = 1L;
        private String lastModified = "2026-12-09T14:00:00Z";

        private ManufacturingOrderDto build() {
            return new ManufacturingOrderDto(
                    orderNumber,
                    productCode,
                    units,
                    scheduledStart,
                    urgency,
                    state,
                    revision,
                    lastModified
            );
        }
    }
}