package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;

class ManufacturingOrderHttpClientNetworkTest {

    private static final String PATH = "/api/production-orders";

    private HttpServer server;
    private CountDownLatch releaseResponse;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0),
                0
        );

        releaseResponse = new CountDownLatch(1);
    }

    @AfterEach
    void tearDown() {
        releaseResponse.countDown();

        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @Timeout(15)
    void shouldFetchOrdersOverRealNetworkConnection() {
        String payload = """
                [
                    {
                        "order_number": "PO-1001",
                        "units": 10
                    }
                ]
                """;

        server.createContext(PATH, exchange -> {
            try {
                byte[] body = payload.getBytes(StandardCharsets.UTF_8);

                exchange.getResponseHeaders().set(
                        "Content-Type",
                        "application/json"
                );

                exchange.sendResponseHeaders(200, body.length);

                try (var output = exchange.getResponseBody()) {
                    output.write(body);
                }
            } finally {
                exchange.close();
            }
        });

        server.start();

        var client = createClient(2000);

        assertEquals(payload, client.fetchOrders());
    }

    @Test
    @Timeout(15)
    void shouldFailWhenServerExceedsReadTimeout()
            throws InterruptedException {

        var requestReceived = new CountDownLatch(1);

        server.createContext(PATH, exchange -> {
            requestReceived.countDown();

            try {
                releaseResponse.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });

        server.start();

        var client = createClient(300);

        var exception = assertThrows(
                ResourceAccessException.class,
                client::fetchOrders
        );

        assertInstanceOf(
                SocketTimeoutException.class,
                exception.getMostSpecificCause()
        );

        assertTrue(
                requestReceived.await(2, TimeUnit.SECONDS)
        );
    }

    private ManufacturingOrderHttpClient createClient(
            int readTimeout
    ) {
        var properties = new ManufacturingProperties(
                URI.create(
                        "http://127.0.0.1:" + server.getAddress().getPort()
                ),
                2000,
                readTimeout,
                new ManufacturingProperties.Synchronization(
                        ManufacturingProperties.SynchronizationMode.FULL,
                        "manufacturer-a",
                        50
                )
        );

        return new ManufacturingIngestionConfiguration()
                .manufacturingOrderHttpClient(
                        RestClient.builder(),
                        properties
                );
    }

}