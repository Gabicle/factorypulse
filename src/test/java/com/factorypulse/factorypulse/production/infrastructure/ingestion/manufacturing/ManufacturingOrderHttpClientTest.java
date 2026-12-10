package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ManufacturingOrderHttpClientTest {

    private static final String BASE_URL = "http://localhost:8081";

    private MockRestServiceServer server;
    private ManufacturingOrderHttpClient client;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder()
                .baseUrl(BASE_URL);

        server = MockRestServiceServer.bindTo(builder)
                .build();

        client = new ManufacturingOrderHttpClient(
                builder.build()
        );
    }

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void shouldFetchRawJsonPayload() {
        String payload = """
                [
                    {
                        "order_number": "PO-1001",
                        "units": 10
                    }
                ]
                """;

        expectGet()
                .andRespond(withSuccess(
                        payload,
                        MediaType.APPLICATION_JSON
                ));

        assertEquals(payload, client.fetchOrders());
    }

    @Test
    void shouldAcceptEmptyJsonArray() {
        expectGet()
                .andRespond(withSuccess(
                        "[]",
                        MediaType.APPLICATION_JSON
                ));

        assertEquals("[]", client.fetchOrders());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void shouldRejectEmptyResponseBody(String body) {
        expectGet()
                .andRespond(withSuccess(
                        body,
                        MediaType.APPLICATION_JSON
                ));

        var exception = assertThrows(
                RestClientException.class,
                () -> client.fetchOrders()
        );

        assertEquals(
                "Manufacturing API returned an empty response",
                exception.getMessage()
        );
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {
            "UNAUTHORIZED",
            "NOT_FOUND",
            "INTERNAL_SERVER_ERROR"
    })
    void shouldPropagateHttpErrors(HttpStatus status) {
        expectGet()
                .andRespond(withStatus(status));

        var exception = assertThrows(
                RestClientResponseException.class,
                () -> client.fetchOrders()
        );

        assertEquals(status, exception.getStatusCode());
    }

    @Test
    void shouldRejectUnexpectedSuccessfulStatus() {
        expectGet()
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThrows(
                RestClientException.class,
                () -> client.fetchOrders()
        );
    }

    private ResponseActions expectGet() {
        return server.expect(
                        requestTo(BASE_URL + "/api/production-orders")
                )
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(
                        HttpHeaders.ACCEPT,
                        MediaType.APPLICATION_JSON_VALUE
                ));
    }
}