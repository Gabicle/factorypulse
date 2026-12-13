package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class QualitySourceTestConfiguration {

    @Bean
    PostgreSQLContainer qualitySourceContainer() {
        return new PostgreSQLContainer("postgres:17")
                .withDatabaseName("quality_source_test")
                .withUsername("quality_test")
                .withPassword("quality_test");
    }

    @Bean
    DynamicPropertyRegistrar qualitySourceProperties(
            @Qualifier("qualitySourceContainer")
            PostgreSQLContainer container
    ) {
        return registry -> {
            registry.add(
                    "factorypulse.quality.datasource.jdbc-url",
                    container::getJdbcUrl
            );

            registry.add(
                    "factorypulse.quality.datasource.username",
                    container::getUsername
            );

            registry.add(
                    "factorypulse.quality.datasource.password",
                    container::getPassword
            );
        };
    }
}