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

    @Test
    void shouldFetchChangesAfterCheckpoint() {
        String payload = """
            {
                "next_sequence": 106,
                "changes": []
            }
            """;

        expectChangesGet(105L, 50)
                .andRespond(withSuccess(
                        payload,
                        MediaType.APPLICATION_JSON
                ));

        assertEquals(payload, client.fetchChanges(105L, 50));
    }

    @Test
    void shouldFetchChangesFromBeginning() {
        String payload = """
            {
                "next_sequence": 0,
                "changes": []
            }
            """;

        expectChangesGet(0L, 100)
                .andRespond(withSuccess(
                        payload,
                        MediaType.APPLICATION_JSON
                ));

        assertEquals(payload, client.fetchChanges(0L, 100));
    }

    @Test
    void shouldAcceptEmptyChangePage() {
        String payload = """
            {
                "next_sequence": 3,
                "changes": []
            }
            """;

        expectChangesGet(3L, 2)
                .andRespond(withSuccess(
                        payload,
                        MediaType.APPLICATION_JSON
                ));

        assertEquals(payload, client.fetchChanges(3L, 2));
    }

    @Test
    void shouldRejectNegativeCheckpoint() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.fetchChanges(-1L, 100)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 101})
    void shouldRejectInvalidPageSize(int limit) {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.fetchChanges(0L, limit)
        );
    }

    @Test
    void shouldPropagateIncrementalExtractionFailure() {
        expectChangesGet(105L, 50)
                .andRespond(
                        withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                );

        var exception = assertThrows(
                RestClientResponseException.class,
                () -> client.fetchChanges(105L, 50)
        );

        assertEquals(
                HttpStatus.INTERNAL_SERVER_ERROR,
                exception.getStatusCode()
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

    private ResponseActions expectChangesGet(long after, int limit) {
        return server.expect(
                        requestTo(
                                BASE_URL
                                        + "/api/production-order-changes"
                                        + "?after=" + after
                                        + "&limit=" + limit
                        )
                )
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(
                        HttpHeaders.ACCEPT,
                        MediaType.APPLICATION_JSON_VALUE
                ));
    }
}