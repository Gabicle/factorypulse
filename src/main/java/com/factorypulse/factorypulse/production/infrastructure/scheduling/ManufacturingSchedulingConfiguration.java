package com.factorypulse.factorypulse.production.infrastructure.scheduling;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
        prefix = "factorypulse.manufacturing.scheduling",
        name = "enabled",
        havingValue = "true"
)
public class ManufacturingSchedulingConfiguration {

    @Bean
    public ManufacturingSynchronizationScheduler manufacturingSynchronizationScheduler(
            ManufacturingOrderSynchronization synchronization
    ) {
        return new ManufacturingSynchronizationScheduler(synchronization);
    }
}