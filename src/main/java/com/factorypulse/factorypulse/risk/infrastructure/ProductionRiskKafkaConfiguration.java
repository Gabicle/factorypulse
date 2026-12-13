package com.factorypulse.factorypulse.risk.infrastructure;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "factorypulse.risk.kafka.enabled", havingValue = "true")
class ProductionRiskKafkaConfiguration {

    static final String TOPIC = "production.risk-alerts";

    @Bean
    NewTopic productionRiskAlertTopic() {
        return TopicBuilder.name(TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    OutboxRelay productionRiskOutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
        return new OutboxRelay(jdbc, kafka);
    }

    static class OutboxRelay {

        private final JdbcClient jdbc;
        private final KafkaTemplate<String, String> kafka;

        OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
            this.jdbc = jdbc;
            this.kafka = kafka;
        }

        @Scheduled(fixedDelayString = "${factorypulse.risk.kafka.fixed-delay-ms:1000}")
        @Transactional
        public void publishNext() {
            var pending = jdbc.sql("""
                    SELECT sequence, order_id, payload::text
                    FROM production_risk_outbox
                    WHERE published_at IS NULL
                    ORDER BY sequence
                    LIMIT 1
                    FOR UPDATE
                    """)
                    .query((row, index) -> new OutboxRecord(row.getLong(1), row.getString(2), row.getString(3)))
                    .optional();
            if (pending.isEmpty()) {
                return;
            }

            var event = pending.orElseThrow();
            try {
                kafka.send(TOPIC, event.orderId(), event.payload()).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Risk alert publication interrupted", exception);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException exception) {
                throw new IllegalStateException("Risk alert publication failed", exception);
            }
            jdbc.sql("UPDATE production_risk_outbox SET published_at = CURRENT_TIMESTAMP WHERE sequence = :sequence")
                    .param("sequence", event.sequence())
                    .update();
        }

        private record OutboxRecord(long sequence, String orderId, String payload) {
        }
    }
}
