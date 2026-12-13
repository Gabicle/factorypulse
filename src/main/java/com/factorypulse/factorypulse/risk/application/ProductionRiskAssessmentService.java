package com.factorypulse.factorypulse.risk.application;

import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryEstimateRepository;
import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.production.application.port.BillOfMaterialsRepository;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment;
import com.factorypulse.factorypulse.risk.domain.ProductionRiskEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProductionRiskAssessmentService {

    private final ProductionOrderRepository production;
    private final BillOfMaterialsRepository bills;
    private final InventoryRepository inventory;
    private final PurchaseOrderRepository procurement;
    private final SupplierDeliveryEstimateRepository supplier;
    private final QualityInspectionRepository quality;
    private final Clock clock;
    private final ProductionRiskEngine engine = new ProductionRiskEngine();

    public ProductionRiskAssessmentService(ProductionOrderRepository production, BillOfMaterialsRepository bills,
                                           InventoryRepository inventory, PurchaseOrderRepository procurement,
                                           SupplierDeliveryEstimateRepository supplier, QualityInspectionRepository quality,
                                           Clock clock) {
        this.production = production;
        this.bills = bills;
        this.inventory = inventory;
        this.procurement = procurement;
        this.supplier = supplier;
        this.quality = quality;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<ProductionRiskAssessment> assess() {
        var orders = production.findPlanned();
        var billByProduct = orders.stream().map(ProductionOrder::productId).distinct()
                .map(bills::findByProductId).flatMap(Optional::stream)
                .collect(Collectors.toMap(BillOfMaterials::productId, bill -> bill));
        var components = billByProduct.values().stream().flatMap(bill -> bill.lines().stream())
                .map(line -> line.componentId()).distinct().toList();
        var stock = components.stream().map(inventory::findByComponentId).flatMap(Optional::stream)
                .collect(Collectors.toMap(InventorySnapshot::componentId, snapshot -> snapshot));
        var purchases = components.stream().flatMap(component -> procurement.findByComponentId(component).stream())
                .toList();
        var estimates = purchases.stream().filter(purchase -> purchase.expectedRemainingQuantity() > 0)
                .map(purchase -> supplier.findByPurchaseOrderAndSupplier(purchase.id(), purchase.supplierId()))
                .flatMap(Optional::stream).toList();
        var observations = components.stream().collect(Collectors.toMap(component -> component,
                component -> quality.findByComponentId(component).stream()
                        .map(inspection -> new ProductionRiskAssessment.QualityObservation(inspection.id().value(),
                                inspection.inspectedAt(), inspection.inspectedQuantity(), inspection.rejectedQuantity()))
                        .sorted(Comparator.comparing(ProductionRiskAssessment.QualityObservation::inspectedAt)
                                .thenComparing(ProductionRiskAssessment.QualityObservation::inspectionId))
                        .toList()));
        return engine.assess(orders, billByProduct, stock, purchases, estimates, observations, LocalDate.now(clock));
    }
}
