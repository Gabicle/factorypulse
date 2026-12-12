package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class ManufacturingOrderChangePageDecoderTest {

    private final JsonMapper objectMapper = JsonMapper.builder().build();

    private final ManufacturingOrderChangePageDecoder decoder =
            new ManufacturingOrderChangePageDecoder(
                    objectMapper,
                    new ManufacturingOrderJsonDecoder(objectMapper)
            );

    @Test
    void shouldDecodeValidPage() {
        var result = decoder.decode(
                page(2, change(1), change(2)),
                0,
                10
        );

        assertEquals(2L, result.nextSequence());
        assertEquals(2, result.changes().size());

        assertEquals(1L, result.changes().get(0).sequence());
        assertEquals(2L, result.changes().get(1).sequence());

        assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                result.changes().getFirst().result()
        );
    }

    @Test
    void shouldAcceptGapsBetweenSequences() {
        var result = decoder.decode(
                page(15, change(11), change(15)),
                10,
                10
        );

        assertEquals(15L, result.nextSequence());
        assertEquals(2, result.changes().size());
    }

    @Test
    void shouldDecodeEmptyPage() {
        var result = decoder.decode(
                page(10),
                10,
                10
        );

        assertTrue(result.isEmpty());
        assertEquals(10L, result.nextSequence());
    }

    @Test
    void shouldPreserveInvalidOrderSequence() {
        var invalidChange = """
                {
                    "sequence": 2,
                    "order": "invalid-order"
                }
                """;

        var result = decoder.decode(
                page(3, change(1), invalidChange, change(3)),
                0,
                10
        );

        assertEquals(3L, result.nextSequence());
        assertEquals(3, result.changes().size());

        var invalid = result.changes().get(1);

        assertEquals(2L, invalid.sequence());

        assertInstanceOf(
                ManufacturingOrderDecodingResult.Invalid.class,
                invalid.result()
        );

        assertInstanceOf(
                ManufacturingOrderDecodingResult.Decoded.class,
                result.changes().get(2).result()
        );
    }

    @Test
    void shouldRejectDuplicateSequences() {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(
                        page(1, change(1), change(1)),
                        0,
                        10
                )
        );
    }

    @Test
    void shouldRejectDescendingSequences() {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(
                        page(2, change(3), change(2)),
                        0,
                        10
                )
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {9L, 10L})
    void shouldRejectSequenceAtOrBelowCheckpoint(long sequence) {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(
                        page(sequence, change(sequence)),
                        10,
                        10
                )
        );
    }

    @Test
    void shouldRejectIncorrectNextSequence() {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(
                        page(5, change(1), change(2)),
                        0,
                        10
                )
        );
    }

    @Test
    void shouldRejectEmptyPageThatAdvancesCheckpoint() {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(page(11), 10, 10)
        );
    }

    @Test
    void shouldRejectPageExceedingRequestedLimit() {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(
                        page(3, change(1), change(2), change(3)),
                        0,
                        2
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"10\"",
            "1.5",
            "-1",
            "null",
            "9223372036854775808"
    })
    void shouldRejectInvalidNextSequence(String value) {
        String payload = """
                {
                    "next_sequence": %s,
                    "changes": []
                }
                """.formatted(value);

        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(payload, 0, 10)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "[]",
            "{\"next_sequence\": 0}",
            "{\"next_sequence\": 0, \"changes\": {}}",
            "{\"next_sequence\": 1, \"changes\": [{}]}"
    })
    void shouldRejectInvalidPageStructure(String payload) {
        assertThrows(IllegalArgumentException.class, () ->
                decoder.decode(payload, 0, 10)
        );
    }

    @Test
    void shouldRejectMalformedJson() {
        assertThrows(tools.jackson.core.JacksonException.class, () ->
                decoder.decode("{", 0, 10)
        );
    }

    @Test
    void shouldReturnImmutableChanges() {
        var result = decoder.decode(
                page(1, change(1)),
                0,
                10
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> result.changes().clear()
        );
    }

    private String page(long nextSequence, String... changes) {
        return """
                {
                    "next_sequence": %d,
                    "changes": [%s]
                }
                """.formatted(
                nextSequence,
                String.join(",", changes)
        );
    }

    private String change(long sequence) {
        return """
                {
                    "sequence": %d,
                    "order": {
                        "order_number": "PO-1042",
                        "product_code": "ENGINE-X100",
                        "units": 10,
                        "scheduled_start": "2027-01-15",
                        "urgency": "high",
                        "state": "planned",
                        "revision": 1,
                        "last_modified": "2026-12-10T10:00:00Z"
                    }
                }
                """.formatted(sequence);
    }
}