package com.factorypulse.factorypulse.inventory.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class InventorySnapshotTest {

    private static final ComponentId COMPONENT_ID =
            new ComponentId("BR-208");

    private static final Instant UPDATED_AT =
            Instant.parse("2026-12-08T10:00:00Z");

    private InventorySnapshot snapshot(
            long onHand,
            long reserved,
            long rejected
    ) {
        return new InventorySnapshot(
                COMPONENT_ID,
                onHand,
                reserved,
                rejected,
                1L,
                UPDATED_AT
        );
    }

    @Test
    void shouldCalculateAvailableQuantity() {
        var inventory = snapshot(100, 30, 10);

        assertEquals(60L, inventory.availableQuantity());
    }

    @Test
    void shouldAcceptEmptyInventory() {
        var inventory = snapshot(0, 0, 0);

        assertEquals(0L, inventory.availableQuantity());
    }

    @Test
    void shouldAcceptFullyCommittedInventory() {
        var inventory = snapshot(100, 90, 10);

        assertEquals(0L, inventory.availableQuantity());
    }

    @Test
    void shouldRejectNegativeOnHandQuantity() {
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(-1, 0, 0)
        );
    }

    @Test
    void shouldRejectNegativeReservedQuantity() {
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(100, -1, 0)
        );
    }

    @Test
    void shouldRejectNegativeRejectedQuantity() {
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(100, 0, -1)
        );
    }

    @Test
    void shouldRejectReservedAndRejectedExceedingOnHand() {
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(100, 80, 30)
        );
    }

    @Test
    void shouldRejectInventoryEvenWhenAdditionWouldOverflow() {
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(Long.MAX_VALUE, Long.MAX_VALUE, 1)
        );
    }

    @Test
    void shouldHandleMaximumValidInventory() {
        var inventory = snapshot(Long.MAX_VALUE, 0, 0);

        assertEquals(Long.MAX_VALUE, inventory.availableQuantity());
    }

    @Test
    void shouldRejectNullComponentId() {
        assertThrows(NullPointerException.class, () ->
                new InventorySnapshot(
                        null, 100, 30, 10, 1L, UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullSourceUpdatedAt() {
        assertThrows(NullPointerException.class, () ->
                new InventorySnapshot(
                        COMPONENT_ID, 100, 30, 10, 1L, null
                )
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, 0L})
    void shouldRejectNonPositiveSourceVersion(long version) {
        assertThrows(IllegalArgumentException.class, () ->
                new InventorySnapshot(
                        COMPONENT_ID, 100, 30, 10, version, UPDATED_AT
                )
        );
    }
}