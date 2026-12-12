package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
class ManufacturingOrderSynchronizationIntegrationTest {

    @Autowired
    private ManufacturingIngestionConfiguration configuration;

    @Autowired
    private ManufacturingOrderJsonIngestion ingestion;

    @Autowired
    private ProductionOrderRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RestClient.Builder restClientBuilder;

    private HttpServer server;
    private ManufacturingOrderSynchronization synchronization;

    @BeforeEach
    void setUp() throws IOException {
        cleanDatabase();

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0),
                0
        );

        var properties = new ManufacturingProperties(
                URI.create(
                        "http://127.0.0.1:" + server.getAddress().getPort()
                ),
                2000,
                5000,
                new ManufacturingProperties.Synchronization(
                        ManufacturingProperties.SynchronizationMode.FULL,
                        "manufacturer-a",
                        50
                )
        );

        var client = configuration.manufacturingOrderHttpClient(
                restClientBuilder.clone(),
                properties
        );

        synchronization = new ManufacturingOrderSynchronization(
                client,
                ingestion
        );
    }

    @AfterEach
    void tearDown() {
        try {
            if (server != null) {
                server.stop(0);
            }
        } finally {
            cleanDatabase();
        }
    }

    @Test
    void shouldSynchronizeOrdersFromExternalApi() {
        respondWith(200, payload());

        var result = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 0),
                result
        );

        var first = repository.findById(
                new ProductionOrderId("PO-1001")
        ).orElseThrow();

        var second = repository.findById(
                new ProductionOrderId("PO-1002")
        ).orElseThrow();

        assertEquals(10, first.quantity());
        assertEquals(20, second.quantity());

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldSynchronizeIdempotently() {
        respondWith(200, payload());

        var firstResult = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 0),
                firstResult
        );

        var secondResult = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 2, 0, 0),
                secondResult
        );

        assertEquals(2L, countOrders());
    }

    @Test
    void shouldNotPersistOrdersWhenExternalApiFails() {
        respondWith(500, payload());

        var exception = assertThrows(
                RestClientResponseException.class,
                synchronization::synchronize
        );

        assertEquals(
                HttpStatus.INTERNAL_SERVER_ERROR,
                exception.getStatusCode()
        );

        assertEquals(0L, countOrders());
    }

    private void respondWith(int statusCode, String payload) {
        server.createContext("/api/production-orders", exchange -> {
            try {
                byte[] body = payload.getBytes(StandardCharsets.UTF_8);

                exchange.getResponseHeaders().set(
                        "Content-Type",
                        "application/json"
                );

                exchange.sendResponseHeaders(
                        statusCode,
                        body.length
                );

                try (var output = exchange.getResponseBody()) {
                    output.write(body);
                }
            } finally {
                exchange.close();
            }
        });

        server.start();
    }

    private void cleanDatabase() {
        jdbcClient.sql("DELETE FROM production_orders")
                .update();
    }

    private long countOrders() {
        return jdbcClient.sql("""
                SELECT COUNT(*)
                FROM production_orders
                """)
                .query(Long.class)
                .single();
    }

    private String payload() {
        return """
                [
                    {
                        "order_number": "PO-1001",
                        "product_code": "ENGINE-X100",
                        "units": 10,
                        "scheduled_start": "2027-01-15",
                        "urgency": "high",
                        "state": "planned",
                        "revision": 1,
                        "last_modified": "2026-12-08T10:00:00Z"
                    },
                    {
                        "order_number": "PO-1002",
                        "product_code": "ENGINE-X100",
                        "units": 20,
                        "scheduled_start": "2027-01-16",
                        "urgency": "normal",
                        "state": "planned",
                        "revision": 1,
                        "last_modified": "2026-12-08T10:00:00Z"
                    }
                ]
                """;
    }
}