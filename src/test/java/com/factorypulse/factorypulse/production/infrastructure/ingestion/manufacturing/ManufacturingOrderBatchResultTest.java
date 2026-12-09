package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class ManufacturingOrderBatchResultTest {

    @ParameterizedTest
    @CsvSource({
            "-1,  0,  0,  0,  0",
            " 0, -1,  0,  0,  0",
            " 0,  0, -1,  0,  0",
            " 0,  0,  0, -1,  0",
            " 0,  0,  0,  0, -1"
    })
    void shouldRejectNegativeCounts(
            int applied,
            int stale,
            int duplicate,
            int conflict,
            int invalid
    ) {
        assertThrows(IllegalArgumentException.class, () ->
                new ManufacturingOrderBatchResult(
                        applied,
                        stale,
                        duplicate,
                        conflict,
                        invalid
                )
        );
    }

    @Test
    void shouldCalculateTotalProcessed() {
        var result = new ManufacturingOrderBatchResult(
                10, 5, 3, 2, 1
        );

        assertEquals(21L, result.totalProcessed());
    }

    @Test
    void shouldCalculateTotalWithoutIntegerOverflow() {
        var result = new ManufacturingOrderBatchResult(
                Integer.MAX_VALUE,
                Integer.MAX_VALUE,
                Integer.MAX_VALUE,
                Integer.MAX_VALUE,
                Integer.MAX_VALUE
        );

        assertEquals(10_737_418_235L, result.totalProcessed());
    }
}