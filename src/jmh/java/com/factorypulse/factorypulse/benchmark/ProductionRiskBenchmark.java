package com.factorypulse.factorypulse.benchmark;

import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.BomLine;
import com.factorypulse.factorypulse.production.domain.Priority;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.domain.ProductionOrderStatus;
import com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment;
import com.factorypulse.factorypulse.risk.domain.ProductionRiskEngine;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.openjdk.jmh.annotations.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 3, time = 2)
@Measurement(iterations = 4, time = 2)
@Fork(value = 2, jvmArgsAppend = {"-Xms256m", "-Xmx512m"})
public class ProductionRiskBenchmark {

    @Param({"100", "300"})
    int orderCount;

    @Param({"isolated", "shared"})
    String demandShape;

    private final ProductionRiskEngine engine = new ProductionRiskEngine();
    private final LocalDate today = LocalDate.of(2027, 1, 1);
    private final Instant timestamp = Instant.parse("2027-01-01T00:00:00Z");
    private Map<ProductId, BillOfMaterials> bills;
    private Map<ComponentId, InventorySnapshot> inventory;
    private List<ProductionOrder> orders;

    @Setup
    public void prepare() {
        var entries = new ArrayList<ProductionOrder>(orderCount);
        var billEntries = new java.util.HashMap<ProductId, BillOfMaterials>();
        var stockEntries = new java.util.HashMap<ComponentId, InventorySnapshot>();
        for (int index = 0; index < orderCount; index++) {
            int productIndex = demandShape.equals("shared") ? index % 4 : index;
            var product = new ProductId("P-" + productIndex);
            var part = new ComponentId("C-" + productIndex);
            billEntries.putIfAbsent(product, new BillOfMaterials(product, List.of(new BomLine(part, 1))));
            stockEntries.putIfAbsent(part, new InventorySnapshot(part, orderCount, 0, 0, 1, timestamp));
            entries.add(new ProductionOrder(new ProductionOrderId("O-" + index), product, 3,
                    today.plusDays(index % 5), Priority.NORMAL, ProductionOrderStatus.PLANNED, 1, timestamp));
        }
        bills = Map.copyOf(billEntries);
        inventory = Map.copyOf(stockEntries);
        orders = List.copyOf(entries);
    }

    @Benchmark
    public List<ProductionRiskAssessment> assess() {
        return engine.assess(orders, bills, inventory, List.of(), List.of(), Map.of(), today);
    }
}
