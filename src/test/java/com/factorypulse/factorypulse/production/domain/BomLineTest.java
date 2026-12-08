package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BomLineTest {

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    @Test
    void shouldRejectNullComponentId() {
        assertThrows(NullPointerException.class, () ->
                new BomLine(null, 10)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveQuantityPerProduct(int quantity) {
        assertThrows(IllegalArgumentException.class, () ->
                new BomLine(COMPONENT_ID, quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveProductionQuantity(int quantity) {
        var line = new BomLine(COMPONENT_ID, 10);

        assertThrows(IllegalArgumentException.class, () ->
                line.requiredQuantity(quantity)
        );
    }

    @Test
    void shouldCalculateRequiredQuantity() {
        var line = new BomLine(COMPONENT_ID, 10);

        assertEquals(50L, line.requiredQuantity(5));
    }

    @Test
    void shouldHandleQuantityBeyondIntegerMaxValue() {
        var line = new BomLine(COMPONENT_ID, 50_000);

        assertEquals(
                2_500_000_000L,
                line.requiredQuantity(50_000)
        );
    }

    @Test
    void shouldAcceptMinimumPositiveQuantities() {
        var line = new BomLine(COMPONENT_ID, 1);

        assertEquals(1L, line.requiredQuantity(1));
    }
}