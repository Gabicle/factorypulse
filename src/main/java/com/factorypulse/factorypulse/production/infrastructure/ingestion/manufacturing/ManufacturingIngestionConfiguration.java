package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;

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

    @Bean
    public ManufacturingOrderHttpClient manufacturingOrderHttpClient(
            RestClient.Builder builder,
            @Value("${factorypulse.manufacturing.base-url}")
            String baseUrl,
            @Value("${factorypulse.manufacturing.connect-timeout-ms}")
            int connectTimeout,
            @Value("${factorypulse.manufacturing.read-timeout-ms}")
            int readTimeout
    ) {
        if (connectTimeout <= 0 || readTimeout <= 0) {
            throw new IllegalArgumentException(
                    "HTTP timeouts must be positive"
            );
        }

        var requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);

        var restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();

        return new ManufacturingOrderHttpClient(restClient);
    }

    @Bean
    ManufacturingOrderSynchronization manufacturingOrderSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderJsonIngestion ingestion,
            ManufacturingOrderIncrementalSynchronization incrementalSynchronization,
            @Value("${factorypulse.manufacturing.synchronization.mode}")
            String mode
    ) {
        return switch (mode) {
            case "full" -> new ManufacturingOrderSynchronization(
                    httpClient,
                    ingestion
            );

            case "incremental" -> new ManufacturingOrderSynchronization(
                    incrementalSynchronization
            );

            default -> throw new IllegalArgumentException(
                    "Unsupported manufacturing synchronization mode: " + mode
            );
        };
    }

    @Bean
    ManufacturingOrderChangePageDecoder manufacturingOrderChangePageDecoder(
            JsonMapper objectMapper,
            ManufacturingOrderJsonDecoder orderDecoder
    ) {
        return new ManufacturingOrderChangePageDecoder(
                objectMapper,
                orderDecoder
        );
    }

    @Bean
    ManufacturingOrderChangePageProcessor manufacturingOrderChangePageProcessor(
            ManufacturingOrderIngestionCoordinator coordinator,
            IngestionRejectionRepository rejectionRepository
    ) {
        return new ManufacturingOrderChangePageProcessor(
                coordinator,
                rejectionRepository
        );
    }

    @Bean
    ManufacturingOrderIncrementalSynchronization manufacturingOrderIncrementalSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderChangePageDecoder decoder,
            ManufacturingOrderChangePageProcessor processor,
            IngestionCheckpointRepository checkpointRepository,
            @Value("${factorypulse.manufacturing.synchronization.source-key}")
            String sourceKey,
            @Value("${factorypulse.manufacturing.synchronization.page-size}")
            int pageSize
    ) {
        return new ManufacturingOrderIncrementalSynchronization(
                httpClient,
                decoder,
                processor,
                checkpointRepository,
                sourceKey,
                pageSize
        );
    }
}