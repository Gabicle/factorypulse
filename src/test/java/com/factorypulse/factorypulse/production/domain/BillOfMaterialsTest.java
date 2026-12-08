package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class BillOfMaterialsTest {

    private static final ProductId PRODUCT_ID =
            new ProductId("ENGINE-X100");

    private static final BomLine BEARINGS =
            new BomLine(new ComponentId("BR-208"), 10);

    private static final BomLine TURBINE_BLADES =
            new BomLine(new ComponentId("TB-104"), 20);

    @Test
    void shouldRejectNullProductId() {
        assertThrows(NullPointerException.class, () ->
                new BillOfMaterials(null, List.of(BEARINGS))
        );
    }

    @Test
    void shouldRejectNullLines() {
        assertThrows(NullPointerException.class, () ->
                new BillOfMaterials(PRODUCT_ID, null)
        );
    }

    @Test
    void shouldRejectEmptyLines() {
        assertThrows(IllegalArgumentException.class, () ->
                new BillOfMaterials(PRODUCT_ID, List.of())
        );
    }

    @Test
    void shouldRejectNullLine() {
        List<BomLine> lines = Arrays.asList(BEARINGS, null);

        assertThrows(NullPointerException.class, () ->
                new BillOfMaterials(PRODUCT_ID, lines)
        );
    }

    @Test
    void shouldRejectDuplicateComponents() {
        var duplicate = new BomLine(
                new ComponentId("BR-208"), 5
        );

        assertThrows(IllegalArgumentException.class, () ->
                new BillOfMaterials(
                        PRODUCT_ID,
                        List.of(BEARINGS, duplicate)
                )
        );
    }

    @Test
    void shouldAcceptValidBillOfMaterials() {
        var lines = List.of(BEARINGS, TURBINE_BLADES);

        var bom = new BillOfMaterials(PRODUCT_ID, lines);

        assertEquals(PRODUCT_ID, bom.productId());
        assertEquals(lines, bom.lines());
    }

    @Test
    void shouldDefensivelyCopyLines() {
        var lines = new ArrayList<>(List.of(BEARINGS));

        var bom = new BillOfMaterials(PRODUCT_ID, lines);

        lines.clear();

        assertEquals(List.of(BEARINGS), bom.lines());
    }

    @Test
    void shouldPreventModificationOfExposedLines() {
        var bom = new BillOfMaterials(
                PRODUCT_ID, List.of(BEARINGS)
        );

        assertThrows(UnsupportedOperationException.class, () ->
                bom.lines().add(TURBINE_BLADES)
        );
    }

    @Test
    void shouldCalculateMaterialRequirements() {
        var bom = new BillOfMaterials(
                PRODUCT_ID,
                List.of(BEARINGS, TURBINE_BLADES)
        );

        var requirements = bom.materialRequirements(5);

        assertEquals(
                Map.of(
                        new ComponentId("BR-208"), 50L,
                        new ComponentId("TB-104"), 100L
                ),
                requirements
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void shouldRejectNonPositiveProductionQuantity(int quantity) {
        var bom = new BillOfMaterials(
                PRODUCT_ID,
                List.of(BEARINGS)
        );

        assertThrows(IllegalArgumentException.class, () ->
                bom.materialRequirements(quantity)
        );
    }

    @Test
    void shouldReturnUnmodifiableMaterialRequirements() {
        var bom = new BillOfMaterials(
                PRODUCT_ID,
                List.of(BEARINGS)
        );

        var requirements = bom.materialRequirements(5);

        assertThrows(UnsupportedOperationException.class, () ->
                requirements.put(new ComponentId("VL-302"), 20L)
        );
    }

    @Test
    void shouldHandleLargeMaterialRequirements() {
        var line = new BomLine(
                new ComponentId("BR-208"), 50_000
        );

        var bom = new BillOfMaterials(PRODUCT_ID, List.of(line));

        assertEquals(
                Map.of(new ComponentId("BR-208"), 2_500_000_000L),
                bom.materialRequirements(50_000)
        );
    }
}