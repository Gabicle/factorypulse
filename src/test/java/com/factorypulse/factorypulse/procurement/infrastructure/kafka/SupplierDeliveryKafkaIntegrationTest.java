package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessor;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome.APPLIED;
import static com.factorypulse.factorypulse.procurement.infrastructure.kafka.SupplierDeliveryKafkaConfiguration.DEAD_LETTER_TOPIC;
import static com.factorypulse.factorypulse.procurement.infrastructure.kafka.SupplierDeliveryKafkaConfiguration.TOPIC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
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

    @MockitoSpyBean(name = "kafkaTemplate")
    private KafkaTemplate<?, ?> deadLetterTemplate;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private KafkaListenerEndpointRegistry listeners;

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

    @Test
    @SuppressWarnings("unchecked")
    void shouldHoldOffsetUntilDeadLetterSucceedsThenResumeAndReplayAfterRestart() throws Exception {
        var order = "PUR-" + UUID.randomUUID();
        var accepted = UUID.randomUUID();
        var failed = UUID.randomUUID();
        var acceptedPayload = payload(order, accepted);
        var failedPayload = payload(order, failed);
        var partition = new TopicPartition(TOPIC, 1);
        var deadLetterFailed = new CountDownLatch(1);
        var permitRecovery = new AtomicBoolean(false);
        var processingAttempts = new AtomicInteger();
        var attemptsBeforeRecovery = new AtomicInteger();
        var listener = listeners.getListenerContainers().iterator().next();

        doAnswer(invocation -> {
            processingAttempts.incrementAndGet();
            throw new TransientDataAccessResourceException("Supplier database unavailable");
        }).when(processor).process(argThat(event -> event != null && failed.equals(event.eventId())));
        doAnswer(invocation -> {
            if (!permitRecovery.get()) {
                attemptsBeforeRecovery.compareAndSet(0, processingAttempts.get());
                deadLetterFailed.countDown();
                return CompletableFuture.failedFuture(new IllegalStateException("DLT publication unavailable"));
            }
            return invocation.callRealMethod();
        }).when((KafkaTemplate<String, String>) deadLetterTemplate).send(argThat((ProducerRecord<String, String> record) ->
                record != null && DEAD_LETTER_TOPIC.equals(record.topic()) && failedPayload.equals(record.value())));

        try (var admin = Admin.create(Map.of("bootstrap.servers", broker.getBootstrapServers()))) {
            var first = kafka.send(TOPIC, 1, order, acceptedPayload).get(15, TimeUnit.SECONDS).getRecordMetadata();
            awaitOffset(admin, partition, first.offset() + 1);
            var poison = kafka.send(TOPIC, 1, order, failedPayload).get(15, TimeUnit.SECONDS).getRecordMetadata();
            assertTrue(deadLetterFailed.await(25, TimeUnit.SECONDS));
            assertEquals(4, attemptsBeforeRecovery.get());
            assertEquals(poison.offset(), committedOffset(admin, partition));
            assertTrue(inbox.findById(failed).isEmpty());

            permitRecovery.set(true);
            awaitOffset(admin, partition, poison.offset() + 1);
            try (var consumer = new KafkaConsumer<>(Map.of("bootstrap.servers", broker.getBootstrapServers()),
                    new StringDeserializer(), new StringDeserializer())) {
                var deadLetter = new TopicPartition(DEAD_LETTER_TOPIC, 1);
                consumer.assign(List.of(deadLetter));
                consumer.seekToBeginning(List.of(deadLetter));
                boolean recovered = false;
                long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
                while (!recovered && System.nanoTime() < deadline) {
                    for (var record : consumer.poll(Duration.ofMillis(250))) {
                        recovered |= failedPayload.equals(record.value());
                    }
                }
                assertTrue(recovered, "Exhausted record should be durably available for replay");
            }

            listener.stop();
            listener.start();
            var replay = kafka.send(TOPIC, 1, order, acceptedPayload).get(15, TimeUnit.SECONDS).getRecordMetadata();
            awaitOffset(admin, partition, replay.offset() + 1);
            verify(processor, times(2)).process(argThat(event -> event != null && accepted.equals(event.eventId())));
            assertEquals(APPLIED, inbox.findById(accepted).orElseThrow().outcome().orElseThrow());
        } finally {
            permitRecovery.set(true);
            if (!listener.isRunning()) {
                listener.start();
            }
        }
    }

    private String payload(String order, UUID event) {
        return """
                {"event_id":"%s","event_type":"DELIVERY_DATE_UPDATED","purchase_order_id":"%s",
                "supplier_id":"SUP-001","supplier_revision":1,"expected_delivery_date":"2027-01-22",
                "occurred_at":"2026-12-13T10:00:00Z"}
                """.formatted(event, order);
    }

    private void awaitOffset(Admin admin, TopicPartition partition, long expected) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        long offset;
        do {
            offset = committedOffset(admin, partition);
            if (offset >= expected) {
                assertEquals(expected, offset);
                return;
            }
            Thread.sleep(100);
        } while (System.nanoTime() < deadline);
        assertEquals(expected, offset);
    }

    private long committedOffset(Admin admin, TopicPartition partition) throws Exception {
        var offset = admin.listConsumerGroupOffsets("factorypulse-supplier")
                .partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS).get(partition);
        return offset == null ? -1 : offset.offset();
    }
}
