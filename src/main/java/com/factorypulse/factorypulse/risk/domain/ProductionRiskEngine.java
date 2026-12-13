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
import java.util.HashMap;
import java.util.NavigableMap;
import java.util.TreeMap;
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

        var lastContention = lastContentionDates(demand, inventory, receipts, today);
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
                var contentionDate = lastContention.get(component);
                boolean competing = contentionDate != null
                        && !order.order().plannedStartDate().isAfter(contentionDate);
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

    private Map<ComponentId, LocalDate> lastContentionDates(
            List<Demand> demand,
            Map<ComponentId, InventorySnapshot> inventory,
            Map<ComponentId, List<Receipt>> receipts,
            LocalDate today
    ) {
        Map<ComponentId, NavigableMap<LocalDate, DailyDemand>> demandByComponent = new HashMap<>();
        for (var order : demand) {
            for (var requirement : order.requirements().entrySet()) {
                if (inventory.containsKey(requirement.getKey())) {
                    demandByComponent.computeIfAbsent(requirement.getKey(), ignored -> new TreeMap<>())
                            .merge(order.order().plannedStartDate(),
                                    new DailyDemand(BigInteger.valueOf(requirement.getValue()), 1),
                                    DailyDemand::plus);
                }
            }
        }

        // Every order due on or before a contested deadline shares that contention.
        Map<ComponentId, LocalDate> dates = new HashMap<>();
        for (var component : demandByComponent.entrySet()) {
            var id = component.getKey();
            var stock = BigInteger.valueOf(inventory.get(id).availableQuantity());
            var arrivals = receipts.getOrDefault(id, List.of());
            var cumulative = new DailyDemand(BigInteger.ZERO, 0);
            for (var day : component.getValue().entrySet()) {
                cumulative = cumulative.plus(day.getValue());
                if (cumulative.orders() >= 2
                        && cumulative.units().compareTo(stock.add(receiptsBy(arrivals, today, day.getKey()))) > 0) {
                    dates.put(id, day.getKey());
                }
            }
        }
        return dates;
    }

    private BigInteger receiptsBy(List<Receipt> receipts, LocalDate today, LocalDate deadline) {
        return receipts.stream().filter(receipt -> !receipt.date().isBefore(today) && !receipt.date().isAfter(deadline))
                .map(receipt -> BigInteger.valueOf(receipt.quantity()))
                .reduce(BigInteger.ZERO, BigInteger::add);
    }

    private record DailyDemand(BigInteger units, int orders) {
        DailyDemand plus(DailyDemand other) {
            return new DailyDemand(units.add(other.units), orders + other.orders);
        }
    }

    private record Demand(ProductionOrder order, Map<ComponentId, Long> requirements) {
    }

    private record Receipt(LocalDate date, long quantity) {
    }

    private record DeliveryIdentity(String purchaseOrderId, String supplierId) {
    }
}
