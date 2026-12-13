package com.factorypulse.factorypulse.risk.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class ProductionRiskClockConfiguration {

    @Bean
    Clock productionRiskClock() {
        return Clock.systemUTC();
    }
}
