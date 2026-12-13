package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import com.zaxxer.hikari.HikariDataSource;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        prefix = "factorypulse.quality",
        name = "enabled",
        havingValue = "true"
)
public class QualityDataSourceConfiguration {

    @Bean(defaultCandidate = false, destroyMethod = "close")
    @Qualifier("qualityDataSource")
    @ConfigurationProperties(
            prefix = "factorypulse.quality.datasource"
    )
    public HikariDataSource qualityDataSource() {
        return new HikariDataSource();
    }
}