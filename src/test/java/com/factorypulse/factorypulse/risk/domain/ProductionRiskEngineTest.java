package com.factorypulse.factorypulse.risk.domain;

import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.procurement.domain.*;
import com.factorypulse.factorypulse.production.domain.*;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Map;

import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ProductionRiskEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 10);
    private static final Instant UPDATED = Instant.parse("2027-01-09T12:00:00Z");
    private static final ProductId PRODUCT = new ProductId("P");
    private static final ComponentId PART = new ComponentId("C");
    private static final SupplierId SUPPLIER = new SupplierId("S");
    private static final BillOfMaterials BOM = new BillOfMaterials(PRODUCT, List.of(new BomLine(PART, 1)));
    private final ProductionRiskEngine engine = new ProductionRiskEngine();

    @Test
    void distinguishesMissingBomAndInventoryFromConfirmedZeroStock() {
        var order = order("A", 10, TODAY, Priority.NORMAL);
        var noBom = engine.assess(List.of(order), Map.of(), Map.of(), List.of(), List.of(), Map.of(), TODAY)
                .getFirst();
        assertEquals(INSUFFICIENT_DATA, noBom.status());
        assertTrue(noBom.materials().isEmpty());

        var noStock = assess(List.of(order), null, List.of(), List.of()).getFirst();
        assertEquals(INSUFFICIENT_DATA, noStock.status());
        assertNull(noStock.materials().getFirst().available());
        assertNull(noStock.materials().getFirst().shortage());

        var zero = assess(List.of(order), stock(0), List.of(), List.of()).getFirst();
        assertEquals(BLOCKED, zero.status());
        assertEquals(10L, zero.materials().getFirst().shortage());
    }

    @Test
    void reportsContentionWithoutAllocatingStockAndOrdersByDateThenPriority() {
        var low = order("A", 6, TODAY, Priority.LOW);
        var high = order("B", 6, TODAY, Priority.HIGH);
        var later = order("C", 6, TODAY.plusDays(2), Priority.HIGH);
        var result = assess(List.of(later, low, high), stock(12), List.of(), List.of());

        assertEquals(List.of(high.id(), low.id(), later.id()),
                result.stream().map(ProductionRiskAssessment::orderId).toList());
        result.forEach(assessment -> {
            assertEquals(AT_RISK, assessment.status());
            var material = assessment.materials().getFirst();
            assertTrue(material.competingDemand());
            assertEquals(12L, material.available());
            assertEquals(0L, material.shortage());
        });
        var sufficient = assess(List.of(later, low, high), stock(18), List.of(), List.of());
        assertTrue(sufficient.stream().allMatch(assessment -> assessment.status() == ON_TRACK));
    }

    @Test
    void countsReceiptsOnBothDateBoundariesAndFlagsOverdueReceipts() {
        var deadline = TODAY.plusDays(2);
        var order = order("A", 10, deadline, Priority.NORMAL);
        var purchases = List.of(
                purchase("late", 30, 0, deadline.plusDays(1), PurchaseOrderStatus.OPEN),
                purchase("overdue", 30, 0, TODAY.minusDays(1), PurchaseOrderStatus.OPEN),
                purchase("today", 2, 0, TODAY, PurchaseOrderStatus.OPEN),
                purchase("deadline", 3, 0, deadline, PurchaseOrderStatus.OPEN));
        var assessment = assess(List.of(order), stock(5), purchases, List.of()).getFirst();
        assertEquals(AT_RISK, assessment.status());
        assertEquals(5L, assessment.materials().getFirst().expectedByStart());
        assertTrue(assessment.materials().getFirst().overdueSupply());
    }

    @Test
    void usesOnlyTheEstimateMatchingBothPurchaseOrderAndSupplier() {
        var order = order("A", 10, TODAY, Priority.NORMAL);
        var purchase = purchase("correct", 10, 0, TODAY, PurchaseOrderStatus.OPEN);
        var otherSupplier = new SupplierDeliveryEstimate(purchase.id(), new SupplierId("OTHER"),
                TODAY.plusDays(1), 1, UPDATED);
        var otherPurchase = new SupplierDeliveryEstimate(new PurchaseOrderId("other"), SUPPLIER,
                TODAY.plusDays(1), 1, UPDATED);
        assertEquals(AT_RISK, assess(List.of(order), stock(0), List.of(purchase),
                List.of(otherSupplier, otherPurchase)).getFirst().status());

        var matching = new SupplierDeliveryEstimate(purchase.id(), SUPPLIER, TODAY.plusDays(1), 1, UPDATED);
        assertEquals(BLOCKED, assess(List.of(order), stock(0), List.of(purchase),
                List.of(otherSupplier, matching)).getFirst().status());
    }

    @Test
    void countsOnlyOutstandingUnitsFromEligiblePurchases() {
        var order = order("A", 10, TODAY, Priority.NORMAL);
        var purchases = List.of(
                purchase("open", 2, 0, TODAY, PurchaseOrderStatus.OPEN),
                purchase("partial", 8, 5, TODAY, PurchaseOrderStatus.PARTIALLY_RECEIVED),
                purchase("received", 30, 30, TODAY, PurchaseOrderStatus.RECEIVED),
                purchase("cancelled", 30, 1, TODAY, PurchaseOrderStatus.CANCELLED));
        var material = assess(List.of(order), stock(1), purchases, List.of()).getFirst().materials().getFirst();
        assertEquals(5L, material.expectedByStart());
        assertEquals(4L, material.shortage());
    }

    @Test
    void comparesOverflowingSupplyAndDemandWithoutWrapping() {
        var huge = new BillOfMaterials(PRODUCT, List.of(new BomLine(PART, Integer.MAX_VALUE)));
        var orders = List.of(order("A", Integer.MAX_VALUE, TODAY, Priority.NORMAL),
                order("B", Integer.MAX_VALUE, TODAY, Priority.NORMAL),
                order("C", Integer.MAX_VALUE, TODAY, Priority.NORMAL));
        var receipts = List.of(purchase("one", Long.MAX_VALUE, 0, TODAY, PurchaseOrderStatus.OPEN),
                purchase("two", Long.MAX_VALUE, 0, TODAY, PurchaseOrderStatus.OPEN));
        var result = engine.assess(orders, Map.of(PRODUCT, huge), Map.of(PART, stock(0)),
                receipts, List.of(), Map.of(), TODAY);
        var material = result.getFirst().materials().getFirst();
        assertEquals((long) Integer.MAX_VALUE * Integer.MAX_VALUE, material.required());
        assertEquals(Long.MAX_VALUE, material.expectedByStart());
        assertEquals(0L, material.shortage());
        assertFalse(material.competingDemand());

        var insufficient = engine.assess(orders, Map.of(PRODUCT, huge), Map.of(PART, stock(Long.MAX_VALUE)),
                List.of(), List.of(), Map.of(), TODAY);
        assertTrue(insufficient.stream().allMatch(a -> a.materials().getFirst().competingDemand()));
    }

    @Test
    void exposesQualityObservationsWithoutSubtractingRejectedStockAgain() {
        var order = order("A", 5, TODAY, Priority.NORMAL);
        var stock = new InventorySnapshot(PART, 10, 2, 3, 1, UPDATED);
        var observation = new ProductionRiskAssessment.QualityObservation("I", UPDATED, 10, 3);
        var assessment = engine.assess(List.of(order), Map.of(PRODUCT, BOM), Map.of(PART, stock),
                List.of(), List.of(), Map.of(PART, List.of(observation)), TODAY).getFirst();
        assertEquals(ON_TRACK, assessment.status());
        assertEquals(5L, assessment.materials().getFirst().available());
        assertEquals(List.of(observation), assessment.materials().getFirst().qualityObservations());
    }

    @Test
    void reportsEarlyCompetitionEvenWhenALaterReceiptResolvesIt() {
        var early = order("A", 5, TODAY, Priority.LOW);
        var another = order("B", 5, TODAY, Priority.HIGH);
        var later = order("C", 5, TODAY.plusDays(1), Priority.NORMAL);
        var receipts = List.of(purchase("early", 2, 0, TODAY, PurchaseOrderStatus.OPEN),
                purchase("late", 8, 0, TODAY.plusDays(1), PurchaseOrderStatus.OPEN));
        var result = assess(List.of(later, early, another), stock(5), receipts, List.of());

        assertEquals(List.of(another.id(), early.id(), later.id()),
                result.stream().map(ProductionRiskAssessment::orderId).toList());
        assertTrue(result.get(0).materials().getFirst().competingDemand());
        assertTrue(result.get(1).materials().getFirst().competingDemand());
        assertFalse(result.get(2).materials().getFirst().competingDemand());
        result.forEach(assessment -> assertEquals(0L, assessment.materials().getFirst().shortage()));
    }

    @Test
    void matchesDirectDeadlineComparisonAcrossDeterministicScenarios() {
        var random = new Random(151L);
        for (int scenario = 0; scenario < 60; scenario++) {
            var orders = new ArrayList<ProductionOrder>();
            var purchases = new ArrayList<PurchaseOrder>();
            long stock = random.nextInt(50);
            for (int index = 0; index < 12; index++) {
                orders.add(order("O-" + index, random.nextInt(8) + 1,
                        TODAY.plusDays(random.nextInt(5)), Priority.NORMAL));
                purchases.add(purchase("P-" + index, random.nextInt(8) + 1, 0,
                        TODAY.plusDays(random.nextInt(8) - 1), PurchaseOrderStatus.OPEN));
            }
            var assessments = assess(orders, stock(stock), purchases, List.of());
            for (var assessment : assessments) {
                var due = orders.stream().filter(order -> order.id().equals(assessment.orderId()))
                        .findFirst().orElseThrow().plannedStartDate();
                boolean expected = false;
                for (var cutoff : orders) {
                    var date = cutoff.plannedStartDate();
                    if (date.isBefore(due)) {
                        continue;
                    }
                    var dueOrders = orders.stream().filter(order -> !order.plannedStartDate().isAfter(date)).toList();
                    long quantity = dueOrders.stream().mapToLong(ProductionOrder::quantity).sum();
                    long incoming = purchases.stream().filter(purchase ->
                                    !purchase.expectedDeliveryDate().isBefore(TODAY)
                                            && !purchase.expectedDeliveryDate().isAfter(date))
                            .mapToLong(PurchaseOrder::expectedRemainingQuantity).sum();
                    expected |= dueOrders.size() >= 2 && quantity > stock + incoming;
                }
                assertEquals(expected, assessment.materials().getFirst().competingDemand(),
                        "Scenario " + scenario + ", order " + assessment.orderId().value());
            }
        }
    }

    private List<ProductionRiskAssessment> assess(List<ProductionOrder> orders, InventorySnapshot inventory,
                                                   List<PurchaseOrder> purchases,
                                                   List<SupplierDeliveryEstimate> estimates) {
        return engine.assess(orders, Map.of(PRODUCT, BOM), inventory == null ? Map.of() : Map.of(PART, inventory),
                purchases, estimates, Map.of(), TODAY);
    }

    private ProductionOrder order(String id, int quantity, LocalDate deadline, Priority priority) {
        return new ProductionOrder(new ProductionOrderId(id), PRODUCT, quantity, deadline,
                priority, ProductionOrderStatus.PLANNED, 1, UPDATED);
    }

    private InventorySnapshot stock(long quantity) {
        return new InventorySnapshot(PART, quantity, 0, 0, 1, UPDATED);
    }

    private PurchaseOrder purchase(String id, long ordered, long received, LocalDate date, PurchaseOrderStatus status) {
        return new PurchaseOrder(new PurchaseOrderId(id), SUPPLIER, PART, ordered, received, date, status, 1, UPDATED);
    }
}
