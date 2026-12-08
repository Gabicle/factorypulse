package com.factorypulse.factorypulse.production.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ProductionOrderTest {

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveQuantity(int quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                new ProductionOrderBuilder()
                        .quantity(quantity)
                        .build()
        );
    }

    @Test
    void shouldAcceptPositiveQuantity(){
        assertDoesNotThrow(() ->
                new ProductionOrderBuilder()
                        .quantity(1)
                        .build()
        );

    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSourceVersion(long sourceVersion) {
        assertThrows(IllegalArgumentException.class, () ->
               new ProductionOrderBuilder()
                       .sourceVersion(sourceVersion)
                       .build()
        );
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .id(null)
                        .build()
        );
    }

    @Test
    void shouldRejectNullProductId() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .productId(null)
                        .build()
        );
    }

    @Test
    void shouldRejectNullPlannedStartDate() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .plannedStartDate(null)
                        .build()
        );
    }

    @Test
    void shouldRejectNullPriority() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .priority(null)
                        .build()
        );
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .status(null)
                        .build()
        );
    }

    @Test
    void shouldRejectNullSourceUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .sourceUpdatedAt(null)
                        .build()
        );
    }
}
