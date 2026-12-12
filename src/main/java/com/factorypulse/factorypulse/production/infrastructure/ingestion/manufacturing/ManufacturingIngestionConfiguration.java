package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePageDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderChangePageProcessor;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ManufacturingProperties.class)
public class ManufacturingIngestionConfiguration {

    @Bean
    public ManufacturingOrderHttpClient manufacturingOrderHttpClient(
            RestClient.Builder builder,
            ManufacturingProperties properties
    ) {
        var requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(
                properties.connectTimeoutMs()
        );

        requestFactory.setReadTimeout(
                properties.readTimeoutMs()
        );

        var restClient = builder
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();

        return new ManufacturingOrderHttpClient(restClient);
    }

    @Bean
    ManufacturingOrderSynchronization manufacturingOrderSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderJsonIngestion ingestion,
            ManufacturingOrderIncrementalSynchronization incrementalSynchronization,
            ManufacturingProperties properties
    ) {
        return switch (properties.synchronization().mode()) {
            case FULL -> new ManufacturingOrderSynchronization(
                    httpClient,
                    ingestion
            );

            case INCREMENTAL -> new ManufacturingOrderSynchronization(
                    incrementalSynchronization
            );
        };
    }

    @Bean
    ManufacturingOrderIncrementalSynchronization manufacturingOrderIncrementalSynchronization(
            ManufacturingOrderHttpClient httpClient,
            ManufacturingOrderChangePageDecoder decoder,
            ManufacturingOrderChangePageProcessor processor,
            IngestionCheckpointRepository checkpointRepository,
            ManufacturingProperties properties
    ) {
        var settings = properties.synchronization();

        return new ManufacturingOrderIncrementalSynchronization(
                httpClient,
                decoder,
                processor,
                checkpointRepository,
                settings.sourceKey(),
                settings.pageSize()
        );
    }
}