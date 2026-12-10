package com.factorypulse.factorypulse.production.infrastructure.scheduling;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingSchedulingConfigurationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(
                            ManufacturingSchedulingConfiguration.class
                    )
                    .withBean(
                            ManufacturingOrderSynchronization.class,
                            () -> mock(
                                    ManufacturingOrderSynchronization.class
                            )
                    )
                    .withPropertyValues(
                            "factorypulse.manufacturing.scheduling.initial-delay-ms=3600000",
                            "factorypulse.manufacturing.scheduling.fixed-delay-ms=30000"
                    );

    @Test
    void shouldRegisterSchedulerWhenEnabled() {
        contextRunner
                .withPropertyValues(
                        "factorypulse.manufacturing.scheduling.enabled=true"
                )
                .run(context -> {

                    assertEquals(
                            1,
                            context.getBeansOfType(
                                    ManufacturingSynchronizationScheduler.class
                            ).size()
                    );

                    var processor = context.getBean(
                            ScheduledAnnotationBeanPostProcessor.class
                    );

                    assertEquals(
                            1,
                            processor.getScheduledTasks().size()
                    );
                });
    }

    @Test
    void shouldNotRegisterSchedulerWhenDisabled() {
        contextRunner
                .withPropertyValues(
                        "factorypulse.manufacturing.scheduling.enabled=false"
                )
                .run(context -> {

                    assertTrue(
                            context.getBeansOfType(
                                    ManufacturingSynchronizationScheduler.class
                            ).isEmpty()
                    );
                });
    }

    @Test
    void shouldNotRegisterSchedulerWhenPropertyIsMissing() {
        contextRunner.run(context -> {

            assertTrue(
                    context.getBeansOfType(
                            ManufacturingSynchronizationScheduler.class
                    ).isEmpty()
            );
        });
    }
}