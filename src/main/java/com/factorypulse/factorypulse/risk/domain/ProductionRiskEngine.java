package com.factorypulse.factorypulse.risk.domain;

import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrder;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEstimate;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;

import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.factorypulse.factorypulse.production.domain.ProductionOrderStatus.PLANNED;
import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.*;

public final class ProductionRiskEngine {

    public List<ProductionRiskAssessment> assess(
            List<ProductionOrder> orders,
            Map<ProductId, BillOfMaterials> bills,
            Map<ComponentId, InventorySnapshot> inventory,
            List<PurchaseOrder> purchases,
            List<SupplierDeliveryEstimate> estimates,
            Map<ComponentId, List<ProductionRiskAssessment.QualityObservation>> quality,
            LocalDate today
    ) {
        var supplierDates = estimates.stream().collect(Collectors.toMap(
                estimate -> new DeliveryIdentity(estimate.purchaseOrderId().value(), estimate.supplierId().value()),
                SupplierDeliveryEstimate::expectedDeliveryDate));
        var receipts = purchases.stream().filter(purchase -> purchase.expectedRemainingQuantity() > 0)
                .collect(Collectors.groupingBy(PurchaseOrder::componentId,
                        Collectors.mapping(purchase -> new Receipt(supplierDates.getOrDefault(
                                new DeliveryIdentity(purchase.id().value(), purchase.supplierId().value()),
                                purchase.expectedDeliveryDate()), purchase.expectedRemainingQuantity()),
                                Collectors.toList())));
        var demand = orders.stream().filter(order -> order.status() == PLANNED)
                .sorted(Comparator.comparing(ProductionOrder::plannedStartDate)
                        .thenComparing(ProductionOrder::priority, Comparator.reverseOrder())
                        .thenComparing(order -> order.id().value()))
                .map(order -> new Demand(order, bills.containsKey(order.productId())
                        ? bills.get(order.productId()).materialRequirements(order.quantity())
                        : Map.of()))
                .toList();

        List<ProductionRiskAssessment> assessments = new ArrayList<>();
        for (var order : demand) {
            var materials = new ArrayList<ProductionRiskAssessment.Material>();
            for (var component : order.requirements().keySet().stream()
                    .sorted(Comparator.comparing(ComponentId::value)).toList()) {
                var snapshot = inventory.get(component);
                Long available = snapshot == null ? null : snapshot.availableQuantity();
                var required = order.requirements().get(component);
                var arrivals = receipts.getOrDefault(component, List.of());
                var incoming = receiptsBy(arrivals, today, order.order().plannedStartDate());
                var supply = incoming.add(BigInteger.valueOf(available == null ? 0L : available));
                Long shortage = available == null ? null
                        : BigInteger.valueOf(required).subtract(supply).max(BigInteger.ZERO).longValueExact();
                boolean competing = available != null && demand.stream()
                        .filter(other -> !other.order().plannedStartDate().isBefore(order.order().plannedStartDate()))
                        .filter(other -> other.requirements().containsKey(component))
                        .anyMatch(other -> competingDemand(demand, component, other.order().plannedStartDate(),
                                available, arrivals, today));
                materials.add(new ProductionRiskAssessment.Material(component, required, available,
                        incoming.min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact(), shortage, competing,
                        arrivals.stream().anyMatch(receipt -> receipt.date().isBefore(today)),
                        quality.getOrDefault(component, List.of())));
            }
            var status = ON_TRACK;
            if (materials.stream().anyMatch(material -> material.shortage() != null && material.shortage() > 0)) {
                status = BLOCKED;
            } else if (materials.isEmpty() || materials.stream().anyMatch(material -> material.available() == null)) {
                status = INSUFFICIENT_DATA;
            } else if (materials.stream().anyMatch(material ->
                    material.competingDemand() || material.required() > material.available())) {
                status = AT_RISK;
            }
            assessments.add(new ProductionRiskAssessment(order.order().id(), status, materials));
        }
        return List.copyOf(assessments);
    }

    private boolean competingDemand(List<Demand> demand, ComponentId component, LocalDate deadline,
                                    long stock, List<Receipt> receipts, LocalDate today) {
        var relevant = demand.stream()
                .filter(order -> !order.order().plannedStartDate().isAfter(deadline))
                .filter(order -> order.requirements().containsKey(component))
                .toList();
        if (relevant.size() < 2) {
            return false;
        }
        var required = relevant.stream().map(order -> BigInteger.valueOf(order.requirements().get(component)))
                .reduce(BigInteger.ZERO, BigInteger::add);
        return required.compareTo(receiptsBy(receipts, today, deadline).add(BigInteger.valueOf(stock))) > 0;
    }

    private BigInteger receiptsBy(List<Receipt> receipts, LocalDate today, LocalDate deadline) {
        return receipts.stream().filter(receipt -> !receipt.date().isBefore(today) && !receipt.date().isAfter(deadline))
                .map(receipt -> BigInteger.valueOf(receipt.quantity()))
                .reduce(BigInteger.ZERO, BigInteger::add);
    }

    private record Demand(ProductionOrder order, Map<ComponentId, Long> requirements) {
    }

    private record Receipt(LocalDate date, long quantity) {
    }

    private record DeliveryIdentity(String purchaseOrderId, String supplierId) {
    }
}
