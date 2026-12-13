package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessingResult.EventIdConflict;
import com.factorypulse.factorypulse.procurement.application.SupplierDeliveryEventProcessor;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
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
    NewTopic supplierDeliveryTopic() {
        return TopicBuilder.name(TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic supplierDeliveryDeadLetterTopic() {
        return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(3).replicas(1).build();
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
    SupplierDeliveryListener supplierDeliveryListener(SupplierDeliveryEventProcessor processor) {
        return new SupplierDeliveryListener(decoder, processor);
    }

    static class SupplierDeliveryListener {

        private final SupplierDeliveryEventDecoder decoder;
        private final SupplierDeliveryEventProcessor processor;

        SupplierDeliveryListener(SupplierDeliveryEventDecoder decoder, SupplierDeliveryEventProcessor processor) {
            this.decoder = decoder;
            this.processor = processor;
        }

        @KafkaListener(topics = TOPIC, containerFactory = "supplierDeliveryKafkaListenerFactory", groupId = "factorypulse-supplier",
                properties = {"enable.auto.commit=false", "auto.offset.reset=earliest",
                        "key.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                        "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer"})
        public void receive(ConsumerRecord<String, String> record) {
            SupplierDeliveryEvent event;
            try {
                event = decoder.decode(record.key(), record.value());
            } catch (IllegalArgumentException exception) {
                throw new RejectedSupplierEventException("Invalid supplier event", exception);
            }
            if (processor.process(event) instanceof EventIdConflict conflict) {
                throw new RejectedSupplierEventException("Supplier event ID reused: " + conflict.eventId(), null);
            }
        }
    }

    private static class RejectedSupplierEventException extends RuntimeException {
        RejectedSupplierEventException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
