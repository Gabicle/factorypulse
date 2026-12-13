package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessingResult.DuplicateEvent;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessingResult.EventIdConflict;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessingResult.Processed;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessor;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "factorypulse.procurement.supplier-kafka.enabled", havingValue = "true")
class SupplierDeliveryKafkaConfiguration {

    static final String TOPIC = "supplier.delivery-events";
    static final String DEAD_LETTER_TOPIC = TOPIC + ".DLT";

    private final SupplierDeliveryEventDecoder decoder = new SupplierDeliveryEventDecoder();

    @Bean
    NewTopic supplierDeliveryTopic(@Value("${factorypulse.procurement.supplier-kafka.partitions:3}") int partitions) {
        return TopicBuilder.name(TOPIC).partitions(partitions).replicas(1).build();
    }

    @Bean
    NewTopic supplierDeliveryDeadLetterTopic(@Value("${factorypulse.procurement.supplier-kafka.partitions:3}") int partitions) {
        return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(partitions).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler supplierDeliveryErrorHandler(KafkaOperations<?, ?> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> new TopicPartition(DEAD_LETTER_TOPIC, record.partition()));
        recoverer.setFailIfSendResultIsError(true);

        var backOff = new ExponentialBackOff(250L, 2.0);
        backOff.setMaxInterval(2_000L);
        backOff.setMaxAttempts(3);
        var handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(RejectedSupplierEventException.class);
        return handler;
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<Object, Object> supplierDeliveryKafkaListenerFactory(
            ConsumerFactory<Object, Object> consumerFactory, DefaultErrorHandler supplierDeliveryErrorHandler
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<Object, Object>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(supplierDeliveryErrorHandler);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }

    @Bean
    SupplierDeliveryListener supplierDeliveryListener(SupplierDeliveryEventProcessor processor, MeterRegistry metrics) {
        return new SupplierDeliveryListener(decoder, processor, metrics);
    }

    static class SupplierDeliveryListener {

        private final SupplierDeliveryEventDecoder decoder;
        private final SupplierDeliveryEventProcessor processor;
        private final MeterRegistry metrics;

        SupplierDeliveryListener(SupplierDeliveryEventDecoder decoder, SupplierDeliveryEventProcessor processor,
                                 MeterRegistry metrics) {
            this.decoder = decoder;
            this.processor = processor;
            this.metrics = metrics;
        }

        @KafkaListener(topics = TOPIC, containerFactory = "supplierDeliveryKafkaListenerFactory", groupId = "factorypulse-supplier",
                concurrency = "${factorypulse.procurement.supplier-kafka.concurrency:1}",
                properties = {"enable.auto.commit=false", "auto.offset.reset=earliest",
                        "key.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                        "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer"})
        public void receive(ConsumerRecord<String, String> record) {
            var sample = Timer.start(metrics);
            String outcome = "error";
            try {
                SupplierDeliveryEvent event;
                try {
                    event = decoder.decode(record.key(), record.value());
                } catch (IllegalArgumentException exception) {
                    outcome = "invalid";
                    throw new RejectedSupplierEventException("Invalid supplier event", exception);
                }
                switch (processor.process(event)) {
                    case EventIdConflict conflict -> {
                        outcome = "event_id_conflict";
                        throw new RejectedSupplierEventException("Supplier event ID reused: " + conflict.eventId(), null);
                    }
                    case DuplicateEvent ignored -> outcome = "duplicate_event";
                    case Processed processed -> outcome = processed.outcome().name().toLowerCase(java.util.Locale.ROOT);
                }
            } finally {
                sample.stop(metrics.timer("factorypulse.supplier.processing", "outcome", outcome));
            }
        }
    }

    private static class RejectedSupplierEventException extends RuntimeException {
        RejectedSupplierEventException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
