package com.factorypulse.factorypulse.risk.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "factorypulse.risk.refresh.enabled", havingValue = "true")
class ProductionRiskSchedulingConfiguration {

    private final ProductionRiskRefresh refresh;

    ProductionRiskSchedulingConfiguration(ProductionRiskRefresh refresh) {
        this.refresh = refresh;
    }

    @Scheduled(fixedDelayString = "${factorypulse.risk.refresh.fixed-delay-ms:30000}",
            initialDelayString = "${factorypulse.risk.refresh.initial-delay-ms:5000}")
    void reassess() {
        refresh.refresh();
    }
}
