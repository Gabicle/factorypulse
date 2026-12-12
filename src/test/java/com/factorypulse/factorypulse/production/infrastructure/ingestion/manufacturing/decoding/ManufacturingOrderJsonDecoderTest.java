package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class ManufacturingOrderJsonDecoderTest {

    private ManufacturingOrderJsonDecoder decoder;

    @BeforeEach
    void setUp() {
        decoder = new ManufacturingOrderJsonDecoder(
                JsonMapper.builder().build()
        );
    }

    @Test
    void shouldDecodeValidRecord() {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "10") + "]"
        );

        assertEquals(1, results.size());

        var decoded = assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                results.getFirst()
        );

        var expected = new ManufacturingOrderDto(
                "PO-1001",
                "ENGINE-X100",
                10,
                "2027-01-15",
                "HIGH",
                "PLANNED",
                1L,
                "2026-12-08T10:00:00Z"
        );

        assertEquals(expected, decoded.order());
    }

    @Test
    void shouldRejectIncompatibleQuantityType() {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "\"unknown\"") + "]"
        );

        var invalid = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.getFirst()
        );

        assertEquals("PO-1001", invalid.sourceOrderNumber());
        assertFalse(invalid.reason().isBlank());
    }

    @Test
    void shouldRejectQuantityExceedingIntegerRange() {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "2147483648") + "]"
        );

        var invalid = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.getFirst()
        );

        assertEquals("PO-1001", invalid.sourceOrderNumber());
    }

    @Test
    void shouldDecodeNegativeQuantityWithoutDomainValidation() {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "-5") + "]"
        );

        var decoded = assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                results.getFirst()
        );

        assertEquals(-5, decoded.order().units());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "null",
            "42",
            "true",
            "\"text\"",
            "[]"
    })
    void shouldRejectNonObjectRecord(String record) {
        var results = decoder.decode("[" + record + "]");

        var invalid = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.getFirst()
        );

        assertNull(invalid.sourceOrderNumber());

        assertEquals(
                "Manufacturing record must be a JSON object",
                invalid.reason()
        );
    }

    @Test
    void shouldContinueDecodingAfterInvalidRecord() {
        String payload = """
                [
                    %s,
                    %s,
                    %s
                ]
                """.formatted(
                jsonRecord("PO-1001", "10"),
                jsonRecord("PO-1002", "\"unknown\""),
                jsonRecord("PO-1003", "20")
        );

        var results = decoder.decode(payload);

        assertEquals(3, results.size());

        var first = assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                results.get(0)
        );

        var second = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.get(1)
        );

        var third = assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                results.get(2)
        );

        assertEquals("PO-1001", first.order().orderNumber());
        assertEquals("PO-1002", second.sourceOrderNumber());
        assertEquals("PO-1003", third.order().orderNumber());
    }

    @Test
    void shouldHandleEmptyArray() {
        assertTrue(decoder.decode("[]").isEmpty());
    }

    @Test
    void shouldRejectNonArrayPayload() {
        assertThrows(IllegalArgumentException.class,
                () -> decoder.decode("{}"));
    }

    @Test
    void shouldRejectMalformedJsonDocument() {
        assertThrows(JacksonException.class,
                () -> decoder.decode("[{\"units\": 10"));
    }

    @Test
    void shouldRejectNullPayload() {
        assertThrows(NullPointerException.class,
                () -> decoder.decode(null));
    }

    @Test
    void shouldReturnUnmodifiableResults() {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "10") + "]"
        );

        assertThrows(UnsupportedOperationException.class,
                () -> results.add(results.getFirst()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"10\"", "10.7", "10.0", "true", "{}", "[]"})
    void shouldRejectNonIntegerQuantity(String value) {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", value) + "]"
        );

        var invalid = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.getFirst()
        );

        assertEquals("PO-1001", invalid.sourceOrderNumber());
        assertEquals("units must be a JSON integer", invalid.reason());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"1\"", "1.5", "1.0", "true", "{}", "[]"})
    void shouldRejectNonIntegerRevision(String value) {
        var results = decoder.decode(
                "[" + jsonRecord("PO-1001", "10", value) + "]"
        );

        var invalid = assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                results.getFirst()
        );

        assertEquals("PO-1001", invalid.sourceOrderNumber());
        assertEquals("revision must be a JSON integer", invalid.reason());
    }

    private String jsonRecord(String orderNumber, String units) {
        return jsonRecord(orderNumber, units, "1");
    }

    private String jsonRecord(
            String orderNumber,
            String units,
            String revision
    ) {
        return """
            {
                "order_number": "%s",
                "product_code": "ENGINE-X100",
                "units": %s,
                "scheduled_start": "2027-01-15",
                "urgency": "HIGH",
                "state": "PLANNED",
                "revision": %s,
                "last_modified": "2026-12-08T10:00:00Z"
            }
            """.formatted(orderNumber, units, revision);
    }
}