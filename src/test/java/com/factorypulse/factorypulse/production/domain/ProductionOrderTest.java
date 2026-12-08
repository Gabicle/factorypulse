package com.factorypulse.factorypulse.production.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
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

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t"})
    void shouldRejectInvalidProductId(String productId) {
        assertThrows(IllegalArgumentException.class, () ->
                new ProductionOrderBuilder()
                        .productId(productId)
                        .build()
        );
    }

    @Test
    void shouldNormalizeProductId() {
        var order = new ProductionOrderBuilder()
                .productId("  ENGINE-X100  ")
                .build();

        assertEquals("ENGINE-X100", order.productId());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(NullPointerException.class, () ->
                new ProductionOrderBuilder()
                        .id(null)
                        .build()
        );
    }
}
