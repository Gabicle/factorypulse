package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class ManufacturingIngestionConfiguration {

    @Bean
    public ManufacturingOrderMapper manufacturingOrderMapper() {
        return new ManufacturingOrderMapper();
    }

    @Bean
    public ManufacturingOrderIngestionCoordinator manufacturingOrderIngestionCoordinator(
            ManufacturingOrderMapper mapper,
            ProductionOrderRepository repository
    ) {
        return new ManufacturingOrderIngestionCoordinator(
                mapper,
                repository
        );
    }

    @Bean
    public ManufacturingOrderBatchProcessor manufacturingOrderBatchProcessor(
            ManufacturingOrderIngestionCoordinator coordinator
    ) {
        return new ManufacturingOrderBatchProcessor(coordinator);
    }

    @Bean
    public ManufacturingOrderJsonDecoder manufacturingOrderJsonDecoder(
            JsonMapper jsonMapper
    ) {
        return new ManufacturingOrderJsonDecoder(jsonMapper);
    }

    @Bean
    public ManufacturingOrderJsonIngestion manufacturingOrderJsonIngestion(
            ManufacturingOrderJsonDecoder decoder,
            ManufacturingOrderBatchProcessor processor
    ) {
        return new ManufacturingOrderJsonIngestion(
                decoder,
                processor
        );
    }
}