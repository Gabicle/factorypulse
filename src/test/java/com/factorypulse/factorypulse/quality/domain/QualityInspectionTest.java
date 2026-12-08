package com.factorypulse.factorypulse.quality.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class QualityInspectionTest {

    private static final QualityInspectionId INSPECTION_ID =
            new QualityInspectionId("QI-1001");

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    private static final Instant INSPECTED_AT =
            Instant.parse("2026-12-08T10:00:00Z");

    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-08T14:00:00Z");

    private QualityInspection inspection(
            long inspected,
            long rejected
    ) {
        return new QualityInspection(
                INSPECTION_ID,
                COMPONENT_ID,
                inspected,
                rejected,
                INSPECTED_AT,
                1L,
                UPDATED_AT
        );
    }

    @ParameterizedTest
    @CsvSource({
            "100,  10,  90,  true",
            "100,   0, 100, false",
            "100, 100,   0,  true",
            "1,     0,   1, false",
            "1,     1,   0,  true"
    })
    void shouldCalculateInspectionResults(
            long inspected,
            long rejected,
            long expectedAccepted,
            boolean expectedHasRejections
    ) {
        var inspection = inspection(inspected, rejected);

        assertEquals(expectedAccepted, inspection.acceptedQuantity());
        assertEquals(expectedHasRejections, inspection.hasRejections());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveInspectedQuantity(long quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                inspection(quantity, 0)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 101L})
    void shouldRejectInvalidRejectedQuantity(long quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                inspection(100, quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSourceVersion(long version) {
        assertThrows(IllegalArgumentException.class, () ->
                new QualityInspection(
                        INSPECTION_ID, COMPONENT_ID,
                        100, 10, INSPECTED_AT,
                        version, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectUpdateBeforeInspection() {
        assertThrows(IllegalArgumentException.class, () ->
                new QualityInspection(
                        INSPECTION_ID, COMPONENT_ID,
                        100, 10, INSPECTED_AT,
                        1L, INSPECTED_AT.minusSeconds(1)
                )
        );
    }

    @Test
    void shouldAcceptUpdateAtInspectionTime() {
        assertDoesNotThrow(() ->
                new QualityInspection(
                        INSPECTION_ID, COMPONENT_ID,
                        100, 10, INSPECTED_AT,
                        1L, INSPECTED_AT
                )
        );
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () ->
                new QualityInspection(
                        null, COMPONENT_ID,
                        100, 10, INSPECTED_AT,
                        1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullComponentId() {
        assertThrows(NullPointerException.class, () ->
                new QualityInspection(
                        INSPECTION_ID, null,
                        100, 10, INSPECTED_AT,
                        1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullInspectedAt() {
        assertThrows(NullPointerException.class, () ->
                new QualityInspection(
                        INSPECTION_ID, COMPONENT_ID,
                        100, 10, null,
                        1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullSourceUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new QualityInspection(
                        INSPECTION_ID, COMPONENT_ID,
                        100, 10, INSPECTED_AT,
                        1L, null
                )
        );
    }
}