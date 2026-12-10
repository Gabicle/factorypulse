package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Objects;

public final class ManufacturingOrderHttpClient {

    private final RestClient restClient;

    public ManufacturingOrderHttpClient(RestClient restClient) {
        this.restClient = Objects.requireNonNull(restClient);
    }

    public String fetchOrders() {
        var response = restClient.get()
                .uri("/api/production-orders")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(String.class);

        if (response.getStatusCode().value() != 200) {
            throw new RestClientException(
                    "Unexpected manufacturing API status: "
                            + response.getStatusCode()
            );
        }

        String payload = response.getBody();

        if (payload == null || payload.isBlank()) {
            throw new RestClientException(
                    "Manufacturing API returned an empty response"
            );
        }

        return payload;
    }
}