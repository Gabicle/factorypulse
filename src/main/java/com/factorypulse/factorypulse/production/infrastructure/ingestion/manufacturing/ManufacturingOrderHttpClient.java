package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Objects;

import static com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingPagination.validatePageSize;

public final class ManufacturingOrderHttpClient {

    private final RestClient restClient;

    public ManufacturingOrderHttpClient(RestClient restClient) {
        this.restClient = Objects.requireNonNull(restClient);
    }

    public String fetchOrders() {
        return fetch(
                restClient.get()
                        .uri("/api/production-orders")
        );
    }

    public String fetchChanges(long after, int limit) {

        if (after < 0) {
            throw new IllegalArgumentException(
                    "Change sequence cannot be negative"
            );
        }

        validatePageSize(limit);

        return fetch(
                restClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/production-order-changes")
                                .queryParam("after", after)
                                .queryParam("limit", limit)
                                .build())
        );
    }

    private String fetch(
            RestClient.RequestHeadersSpec<?> request
    ) {
        var response = request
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