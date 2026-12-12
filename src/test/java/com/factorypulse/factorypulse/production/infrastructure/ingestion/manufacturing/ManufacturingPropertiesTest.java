package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingProperties.SynchronizationMode.*;

class ManufacturingPropertiesTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(TestConfiguration.class)
                    .withPropertyValues(
                            "factorypulse.manufacturing.base-url=http://127.0.0.1:8081",
                            "factorypulse.manufacturing.connect-timeout-ms=2000",
                            "factorypulse.manufacturing.read-timeout-ms=5000",
                            "factorypulse.manufacturing.synchronization.mode=full",
                            "factorypulse.manufacturing.synchronization.source-key=manufacturer-a",
                            "factorypulse.manufacturing.synchronization.page-size=50"
                    );

    @Test
    void shouldBindManufacturingProperties() {
        contextRunner.run(context -> {
            assertThat(context)
                    .hasSingleBean(ManufacturingProperties.class);

            var properties = context.getBean(
                    ManufacturingProperties.class
            );

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("http://127.0.0.1:8081"));

            assertThat(properties.connectTimeoutMs()).isEqualTo(2000);
            assertThat(properties.readTimeoutMs()).isEqualTo(5000);

            assertThat(properties.synchronization().mode())
                    .isEqualTo(FULL);

            assertThat(properties.synchronization().sourceKey())
                    .isEqualTo("manufacturer-a");

            assertThat(properties.synchronization().pageSize())
                    .isEqualTo(50);
        });
    }

    @Test
    void shouldBindIncrementalSynchronizationMode() {
        contextRunner
                .withPropertyValues(
                        "factorypulse.manufacturing.synchronization.mode=incremental"
                )
                .run(context -> {
                    var properties = context.getBean(
                            ManufacturingProperties.class
                    );

                    assertThat(properties.synchronization().mode())
                            .isEqualTo(INCREMENTAL);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "factorypulse.manufacturing.base-url=/relative",
            "factorypulse.manufacturing.base-url=ftp://localhost",
            "factorypulse.manufacturing.connect-timeout-ms=0",
            "factorypulse.manufacturing.read-timeout-ms=-1",
            "factorypulse.manufacturing.synchronization.mode=unknown",
            "factorypulse.manufacturing.synchronization.source-key=",
            "factorypulse.manufacturing.synchronization.page-size=0",
            "factorypulse.manufacturing.synchronization.page-size=101"
    })
    void shouldRejectInvalidConfiguration(String property) {
        contextRunner
                .withPropertyValues(property)
                .run(context -> assertThat(context).hasFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ManufacturingProperties.class)
    static class TestConfiguration {
    }
}