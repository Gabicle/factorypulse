package com.factorypulse.factorypulse.risk.infrastructure;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.inventory.application.port.InventoryRepository;
import com.factorypulse.factorypulse.inventory.domain.InventorySnapshot;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessor;
import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.domain.*;
import com.factorypulse.factorypulse.production.application.port.BillOfMaterialsRepository;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.*;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.AT_RISK;
import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.BLOCKED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.application.name=factorypulse-risk-test")
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class ProductionRiskRefreshIntegrationTest {

    @Autowired private ProductionOrderRepository production;
    @Autowired private BillOfMaterialsRepository bills;
    @Autowired private InventoryRepository inventory;
    @Autowired private PurchaseOrderRepository procurement;
    @Autowired private SupplierDeliveryEventProcessor supplier;
    @Autowired private ProductionRiskRefresh refresh;
    @Autowired private JdbcClient jdbc;

    @Test
    void shouldRecordSupplierDelayAndWriteOneOutboxEventPerAssessmentChange() {
        var order = new ProductionOrderId("RISK-ORDER");
        var product = new ProductId("RISK-PRODUCT");
        var component = new ComponentId("RISK-COMPONENT");
        var purchase = new PurchaseOrderId("RISK-PURCHASE");
        var vendor = new SupplierId("RISK-SUPPLIER");
        var start = LocalDate.now(ZoneOffset.UTC).plusDays(10);
        var timestamp = Instant.parse("2026-01-01T00:00:00Z");
        production.applySnapshot(new ProductionOrder(order, product, 10, start,
                Priority.HIGH, ProductionOrderStatus.PLANNED, 1, timestamp));
        bills.replace(new BillOfMaterials(product, List.of(new BomLine(component, 1))));
        inventory.applySnapshot(new InventorySnapshot(component, 8, 2, 1, 1, timestamp));
        procurement.applySnapshot(new PurchaseOrder(purchase, vendor, component, 5, 0,
                start, PurchaseOrderStatus.OPEN, 1, timestamp));

        assertEquals(AT_RISK, refresh.refresh().stream().filter(a -> a.orderId().equals(order))
                .findFirst().orElseThrow().status());

        supplier.process(new SupplierDeliveryEvent(UUID.randomUUID(),
                new SupplierDeliveryEstimate(purchase, vendor, start.plusDays(1), 1, timestamp)));

        var blocked = refresh.refresh().stream().filter(a -> a.orderId().equals(order)).findFirst().orElseThrow();
        assertEquals(BLOCKED, blocked.status());
        assertEquals(5L, blocked.materials().getFirst().shortage());
        refresh.refresh();
        assertEquals(2L, jdbc.sql("SELECT count(*) FROM production_risk_outbox WHERE order_id = :orderId")
                .param("orderId", order.value()).query(Long.class).single());

        verifyRelayRecovery();
    }

    @SuppressWarnings("unchecked")
    private void verifyRelayRecovery() {
        var kafka = (KafkaTemplate<String, String>) mock(KafkaTemplate.class);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Broker unavailable")))
                .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));

        var relay = new ProductionRiskKafkaConfiguration.OutboxRelay(jdbc, kafka);
        assertThrows(IllegalStateException.class, relay::publishNext);
        assertEquals(2L, unpublishedAlerts());
        relay.publishNext();
        assertEquals(1L, unpublishedAlerts());
    }

    private long unpublishedAlerts() {
        return jdbc.sql("SELECT count(*) FROM production_risk_outbox WHERE published_at IS NULL")
                .query(Long.class).single();
    }
}
