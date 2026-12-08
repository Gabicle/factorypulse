package com.factorypulse.factorypulse.production.domain;

import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
}