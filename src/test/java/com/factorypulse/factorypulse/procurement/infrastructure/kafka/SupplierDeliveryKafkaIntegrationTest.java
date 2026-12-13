package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessor;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome.APPLIED;
import static com.factorypulse.factorypulse.procurement.infrastructure.kafka.SupplierDeliveryKafkaConfiguration.DEAD_LETTER_TOPIC;
import static com.factorypulse.factorypulse.procurement.infrastructure.kafka.SupplierDeliveryKafkaConfiguration.TOPIC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = "factorypulse.procurement.supplier-kafka.enabled=true")
@ActiveProfiles("test")
@Import({PostgresTestConfiguration.class, SupplierDeliveryKafkaIntegrationTest.BrokerConfiguration.class})
class SupplierDeliveryKafkaIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class BrokerConfiguration {
        @Bean
        @ServiceConnection
        KafkaContainer kafkaContainer() {
            return new KafkaContainer("apache/kafka:4.2.2");
        }
    }

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private KafkaContainer broker;

    @Autowired
    private SupplierDeliveryInboxRepository inbox;

    @MockitoSpyBean
    private SupplierDeliveryEventProcessor processor;

    @Test
    void shouldDeadLetterMalformedRecordsAndProcessRedelivery() throws Exception {
        var order = "PUR-" + UUID.randomUUID();
        var eventId = UUID.randomUUID();
        var payload = """
                {"event_id":"%s","event_type":"DELIVERY_DATE_UPDATED","purchase_order_id":"%s",
                "supplier_id":"SUP-001","supplier_revision":1,"expected_delivery_date":"2027-01-22",
                "occurred_at":"2026-12-13T10:00:00Z"}
                """.formatted(eventId, order);

        doThrow(new TransientDataAccessResourceException("Supplier database temporarily unavailable"))
                .doCallRealMethod()
                .when(processor).process(argThat(event -> event != null && eventId.equals(event.eventId())));

        kafka.send(TOPIC, 0, order, "{").get(15, TimeUnit.SECONDS);
        kafka.send(TOPIC, 0, order, payload).get(15, TimeUnit.SECONDS);
        kafka.send(TOPIC, 0, order, payload).get(15, TimeUnit.SECONDS);
        kafka.send(TOPIC, 0, order, payload.replace("2027-01-22", "2027-01-23"))
                .get(15, TimeUnit.SECONDS);

        try (var consumer = new KafkaConsumer<>(Map.of(
                "bootstrap.servers", broker.getBootstrapServers(),
                "group.id", UUID.randomUUID().toString(),
                "auto.offset.reset", "earliest",
                "enable.auto.commit", false
        ), new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(DEAD_LETTER_TOPIC));
            int rejected = 0;
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(250))) {
                    if (order.equals(record.key())) {
                        if (rejected == 0) {
                            assertEquals("{", record.value());
                        }
                        rejected++;
                    }
                }
                if (rejected == 2) {
                    var recorded = inbox.findById(eventId).orElseThrow();
                    assertEquals(APPLIED, recorded.outcome().orElseThrow());
                    assertEquals("2027-01-22", recorded.event().estimate().expectedDeliveryDate().toString());
                    verify(processor, times(4))
                            .process(argThat(event -> event != null && eventId.equals(event.eventId())));
                    return;
                }
            }
            fail("Expected malformed and conflicting records in the dead-letter topic");
        }
    }
}
