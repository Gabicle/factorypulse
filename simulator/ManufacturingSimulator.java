import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ManufacturingSimulator {

    private static final String ENDPOINT = "/api/production-orders";

    public static void main(String[] args) throws IOException {

        if (args.length != 1) {
            throw new IllegalArgumentException(
                    "Provide the path to the production orders JSON file"
            );
        }

        Path dataFile = Path.of(args[0])
                .toAbsolutePath()
                .normalize();

        HttpServer server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 8081),
                0
        );

        server.createContext(
                ENDPOINT,
                exchange -> handleRequest(exchange, dataFile)
        );

        Runtime.getRuntime().addShutdownHook(
                new Thread(() -> server.stop(0))
        );

        server.start();

        System.out.println("Manufacturing simulator started");
        System.out.println("Listening on http://127.0.0.1:8081");
        System.out.println("Data file: " + dataFile);
    }

    private static void handleRequest(
            HttpExchange exchange,
            Path dataFile
    ) throws IOException {

        try {
            if (!ENDPOINT.equals(exchange.getRequestURI().getPath())) {
                send(exchange, 404, """
                        {"error": "Not found"}
                        """);

                return;
            }

            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");

                send(exchange, 405, """
                        {"error": "Method not allowed"}
                        """);

                return;
            }

            String payload;

            try {
                payload = Files.readString(
                        dataFile,
                        StandardCharsets.UTF_8
                );
            } catch (IOException exception) {
                System.err.println(exception.getMessage());

                send(exchange, 500, """
                        {"error": "Unable to read manufacturing data"}
                        """);

                return;
            }

            send(exchange, 200, payload);

            System.out.println("Production orders served");

        } finally {
            exchange.close();
        }
    }

    private static void send(
            HttpExchange exchange,
            int status,
            String body
    ) throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type",
                "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, bytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}