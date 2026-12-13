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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.aop.support.AopUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.mockito.ArgumentCaptor;
import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.quality.domain.QualityInspection;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.AT_RISK;
import static com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment.Status.BLOCKED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.application.name=factorypulse-risk-test")
@ActiveProfiles("test")
@Import({PostgresTestConfiguration.class, ProductionRiskRefreshIntegrationTest.RelayConfiguration.class})
class ProductionRiskRefreshIntegrationTest {

    @Autowired private ProductionOrderRepository production;
    @Autowired private BillOfMaterialsRepository bills;
    @Autowired private InventoryRepository inventory;
    @Autowired private PurchaseOrderRepository procurement;
    @Autowired private SupplierDeliveryEventProcessor supplier;
    @Autowired private ProductionRiskRefresh refresh;
    @Autowired private JdbcClient jdbc;
    @Autowired private JsonMapper json;
    @Autowired private QualityInspectionRepository quality;
    @Autowired private ProductionRiskKafkaConfiguration.OutboxRelay relay;
    @Autowired private KafkaTemplate<String, String> relayKafka;

    @TestConfiguration(proxyBeanMethods = false)
    static class RelayConfiguration {

        @Bean
        @Primary
        Clock fixedRiskClock() {
            return Clock.fixed(Instant.parse("2027-01-01T00:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        @Primary
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> relayKafka() {
            return (KafkaTemplate<String, String>) mock(KafkaTemplate.class);
        }

        @Bean
        ProductionRiskKafkaConfiguration.OutboxRelay relay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
            return new ProductionRiskKafkaConfiguration.OutboxRelay(jdbc, kafka);
        }
    }

    @Test
    void shouldRecordSupplierDelayAndWriteOneOutboxEventPerAssessmentChange() {
        var order = new ProductionOrderId("RISK-ORDER");
        var product = new ProductId("RISK-PRODUCT");
        var component = new ComponentId("RISK-COMPONENT");
        var purchase = new PurchaseOrderId("RISK-PURCHASE");
        var vendor = new SupplierId("RISK-SUPPLIER");
        var start = LocalDate.of(2027, 1, 11);
        var timestamp = Instant.parse("2026-01-01T00:00:00Z");
        production.applySnapshot(new ProductionOrder(order, product, 10, start,
                Priority.HIGH, ProductionOrderStatus.PLANNED, 1, timestamp));
        bills.replace(new BillOfMaterials(product, List.of(new BomLine(component, 1))));
        inventory.applySnapshot(new InventorySnapshot(component, 8, 2, 1, 1, timestamp));
        quality.applySnapshot(new QualityInspection(new QualityInspectionId("RISK-INSPECTION"), component,
                8, 1, timestamp, 1, timestamp));
        procurement.applySnapshot(new PurchaseOrder(purchase, vendor, component, 5, 0,
                start, PurchaseOrderStatus.OPEN, 1, timestamp));

        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        assertTrue(AopUtils.isAopProxy(relay));
        assertEquals(AT_RISK, refresh.refresh().stream().filter(a -> a.orderId().equals(order))
                .findFirst().orElseThrow().status());

        supplier.process(new SupplierDeliveryEvent(UUID.randomUUID(),
                new SupplierDeliveryEstimate(purchase, vendor, start.plusDays(1), 1, timestamp)));

        jdbc.sql("ALTER TABLE production_risk_outbox ADD CONSTRAINT reject_new_alert CHECK (FALSE) NOT VALID")
                .update();
        try {
            assertThrows(DataIntegrityViolationException.class, refresh::refresh);
            assertEquals(AT_RISK.name(), jdbc.sql("""
                    SELECT assessment->>'status' FROM production_risk_assessments WHERE order_id = :id
                    """).param("id", order.value()).query(String.class).single());
            assertEquals(1L, unpublishedAlerts());
        } finally {
            jdbc.sql("ALTER TABLE production_risk_outbox DROP CONSTRAINT reject_new_alert").update();
        }

        var blocked = refresh.refresh().stream().filter(a -> a.orderId().equals(order)).findFirst().orElseThrow();
        assertEquals(BLOCKED, blocked.status());
        assertEquals(5L, blocked.materials().getFirst().shortage());
        assertEquals(1L, blocked.materials().getFirst().qualityObservations().getFirst().rejected());
        refresh.refresh();
        assertEquals(2L, jdbc.sql("SELECT count(*) FROM production_risk_outbox WHERE order_id = :orderId")
                .param("orderId", order.value()).query(Long.class).single());

        verifyRelayRecovery();
    }

    private void verifyRelayRecovery() {
        when(relayKafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Broker unavailable")))
                .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));

        var eventId = jdbc.sql("SELECT event_id FROM production_risk_outbox ORDER BY sequence LIMIT 1")
                .query(UUID.class).single();
        assertThrows(IllegalStateException.class, relay::publishNext);
        assertEquals(2L, unpublishedAlerts());

        // Simulate Kafka accepting the event while the database cannot record the acknowledgement.
        jdbc.sql("""
                ALTER TABLE production_risk_outbox
                ADD CONSTRAINT reject_publication_mark CHECK (published_at IS NULL)
                """).update();
        try {
            assertThrows(DataIntegrityViolationException.class, relay::publishNext);
            assertEquals(2L, unpublishedAlerts());
        } finally {
            jdbc.sql("ALTER TABLE production_risk_outbox DROP CONSTRAINT reject_publication_mark").update();
        }

        relay.publishNext();
        assertEquals(1L, unpublishedAlerts());
        var payloads = ArgumentCaptor.forClass(String.class);
        verify(relayKafka, times(3)).send(anyString(), anyString(), payloads.capture());
        for (String payload : payloads.getAllValues()) {
            assertEquals(eventId.toString(), json.readTree(payload).path("eventId").stringValue());
            assertEquals(payloads.getAllValues().getFirst(), payload);
        }
    }

    private long unpublishedAlerts() {
        return jdbc.sql("SELECT count(*) FROM production_risk_outbox WHERE published_at IS NULL")
                .query(Long.class).single();
    }
}
