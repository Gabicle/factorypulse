import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ManufacturingSimulator {

    private static final String ENDPOINT = "/api/production-orders";

    private static final String CHANGES_ENDPOINT = "/api/production-order-changes";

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

        Path changesDirectory = dataFile.resolveSibling("changes");

        server.createContext(
                CHANGES_ENDPOINT,
                exchange -> handleChangesRequest(
                        exchange,
                        changesDirectory
                )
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

    private static void handleChangesRequest(
            HttpExchange exchange,
            Path changesDirectory
    ) throws IOException {

        try {
            if (!CHANGES_ENDPOINT.equals(
                    exchange.getRequestURI().getPath()
            )) {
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

            ChangeQuery query;

            try {
                query = parseChangeQuery(
                        exchange.getRequestURI().getQuery()
                );
            } catch (IllegalArgumentException exception) {
                send(exchange, 400, """
                    {"error": "Invalid after or limit parameter"}
                    """);
                return;
            }

            String response;

            try {
                response = buildChangeResponse(
                        changesDirectory,
                        query
                );
            } catch (IOException | IllegalArgumentException exception) {
                System.err.println(exception.getMessage());

                send(exchange, 500, """
                    {"error": "Unable to retrieve changes"}
                    """);
                return;
            }

            send(exchange, 200, response);

        } finally {
            exchange.close();
        }
    }

    private record ChangeQuery(long after, int limit) {}

    private static ChangeQuery parseChangeQuery(String query) {

        if (query == null) {
            throw new IllegalArgumentException(
                    "Query parameters are required"
            );
        }

        Long after = null;
        Integer limit = null;

        for (String parameter : query.split("&")) {
            String[] parts = parameter.split("=", 2);

            if (parts.length != 2) {
                throw new IllegalArgumentException(
                        "Invalid query parameter"
                );
            }

            switch (parts[0]) {
                case "after" -> {
                    if (after != null) {
                        throw new IllegalArgumentException();
                    }
                    after = Long.parseLong(parts[1]);
                }

                case "limit" -> {
                    if (limit != null) {
                        throw new IllegalArgumentException();
                    }
                    limit = Integer.parseInt(parts[1]);
                }

                default -> throw new IllegalArgumentException(
                        "Unknown query parameter"
                );
            }
        }

        if (after == null || after < 0
                || limit == null || limit < 1 || limit > 100) {

            throw new IllegalArgumentException(
                    "Invalid after or limit"
            );
        }

        return new ChangeQuery(after, limit);
    }

    private static String buildChangeResponse(
            Path changesDirectory,
            ChangeQuery query
    ) throws IOException {

        List<Path> selected;

        try (var files = Files.list(changesDirectory)) {
            selected = files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName()
                            .toString()
                            .matches("[1-9][0-9]*\\.json"))
                    .filter(path -> sequenceOf(path) > query.after())
                    .sorted(Comparator.comparingLong(
                            ManufacturingSimulator::sequenceOf
                    ))
                    .limit(query.limit())
                    .toList();
        }

        long nextSequence = query.after();

        List<String> changes = new ArrayList<>();

        for (Path file : selected) {
            long sequence = sequenceOf(file);

            String order = Files.readString(
                    file,
                    StandardCharsets.UTF_8
            );

            changes.add("""
                {
                    "sequence": %d,
                    "order": %s
                }
                """.formatted(sequence, order));

            nextSequence = sequence;
        }

        return """
            {
                "next_sequence": %d,
                "changes": [
                    %s
                ]
            }
            """.formatted(
                nextSequence,
                String.join(",\n", changes)
        );
    }

    private static long sequenceOf(Path file) {
        String filename = file.getFileName().toString();

        return Long.parseLong(
                filename.substring(0, filename.length() - 5)
        );
    }
}