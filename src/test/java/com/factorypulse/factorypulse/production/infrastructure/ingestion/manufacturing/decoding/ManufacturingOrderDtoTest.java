package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class ManufacturingOrderDtoTest {

    private final JsonMapper jsonMapper =
            JsonMapper.builder().build();

    @Test
    void shouldDeserializeValidJson() {
        String json = """
                {
                    "order_number": "PO-1042",
                    "product_code": "ENGINE-X100",
                    "units": 5,
                    "scheduled_start": "2027-01-15",
                    "urgency": "high",
                    "state": "planned",
                    "revision": 3,
                    "last_modified": "2026-12-09T14:00:00Z"
                }
                """;

        var result = jsonMapper.readValue(
                json, ManufacturingOrderDto.class
        );

        var expected = new ManufacturingOrderDto(
                "PO-1042",
                "ENGINE-X100",
                5,
                "2027-01-15",
                "high",
                "planned",
                3L,
                "2026-12-09T14:00:00Z"
        );

        assertEquals(expected, result);
    }

    @Test
    void shouldPreserveMissingNumericFieldsAsNull() {
        String json = """
                {
                    "order_number": "PO-1042",
                    "product_code": "ENGINE-X100"
                }
                """;

        var result = jsonMapper.readValue(
                json, ManufacturingOrderDto.class
        );

        assertNull(result.units());
        assertNull(result.revision());
    }

    @Test
    void shouldPreserveExplicitNullValues() {
        String json = """
                {
                    "order_number": "PO-1042",
                    "units": null,
                    "revision": null
                }
                """;

        var result = jsonMapper.readValue(
                json, ManufacturingOrderDto.class
        );

        assertNull(result.units());
        assertNull(result.revision());
    }

    @Test
    void shouldRejectMalformedJson() {
        String json = """
                {
                    "order_number": "PO-1042",
                    "units":
                """;

        assertThrows(JacksonException.class, () ->
                jsonMapper.readValue(
                        json, ManufacturingOrderDto.class
                )
        );
    }
}