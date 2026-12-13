package com.factorypulse.factorypulse.benchmark;

import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Measures equivalent JDBC transactions and component lookups in a disposable PostgreSQL instance. */
public final class DatabaseBenchmark {

    private static final int WRITE_ROWS = 200;
    private static final int LOOKUP_ROWS = 100_000;
    private static final int LOOKUPS = 50;
    private static final int TRIALS = 5;

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Expected a new output directory outside the repository");
        }
        Path output = Path.of(args[0]).toAbsolutePath().normalize();
        if (output.startsWith(Path.of("").toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("Keep benchmark artifacts outside the repository");
        }
        Files.createDirectory(output);

        try (var postgres = new PostgreSQLContainer("postgres:17")) {
            postgres.start();
            try (var connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                try (var second = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                    run(connection, second, output);
                }
            }
        }
    }

    private static void run(Connection connection, Connection second, Path output) throws Exception {
        try (var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE bench_writes (id int PRIMARY KEY, quantity bigint NOT NULL)");
            statement.execute("""
                    CREATE TABLE bench_lookup AS
                    SELECT n AS id, 'C-' || (n %% 10000) AS component_id
                    FROM generate_series(1, %d) AS n
                    """.formatted(LOOKUP_ROWS));
            statement.execute("ANALYZE bench_lookup");
        }

        List<String> samples = new ArrayList<>();
        samples.add("scenario,trial,operations,nanoseconds");
        for (int trial = -2; trial < TRIALS; trial++) {
            for (int variant = 0; variant < 2; variant++) {
                boolean batch = Math.floorMod(trial + variant, 2) == 1;
                long elapsed = write(connection, batch);
                if (trial >= 0) {
                    samples.add("%s,%d,%d,%d".formatted(batch ? "batch" : "individual", trial, WRITE_ROWS, elapsed));
                }
            }
        }
        for (boolean indexed : new boolean[]{false, true}) {
            if (indexed) {
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE INDEX bench_lookup_component ON bench_lookup (component_id)");
                    statement.execute("ANALYZE bench_lookup");
                }
            }
            String label = indexed ? "indexed" : "unindexed";
            for (int trial = -2; trial < TRIALS; trial++) {
                long elapsed = read(connection, 0, LOOKUPS);
                if (trial >= 0) {
                    samples.add("%s,%d,%d,%d".formatted(label, trial, LOOKUPS, elapsed));
                }
            }
            try (var statement = connection.createStatement();
                 var result = statement.executeQuery("""
                         EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
                         SELECT id FROM bench_lookup WHERE component_id = 'C-42'
                         """)) {
                result.next();
                Files.writeString(output.resolve(label + "-plan.json"), result.getString(1));
            }
        }
        try (var workers = Executors.newFixedThreadPool(2)) {
            for (int trial = -2; trial < TRIALS; trial++) {
                long start = System.nanoTime();
                var first = workers.submit(() -> read(connection, 0, LOOKUPS / 2));
                var remainder = workers.submit(() -> read(second, LOOKUPS / 2, LOOKUPS));
                first.get(10, TimeUnit.SECONDS);
                remainder.get(10, TimeUnit.SECONDS);
                long elapsed = System.nanoTime() - start;
                if (trial >= 0) {
                    samples.add("%s,%d,%d,%d".formatted("indexed-parallel", trial, LOOKUPS, elapsed));
                }
            }
        }
        Files.write(output.resolve("database-samples.csv"), samples);
    }

    private static long write(Connection connection, boolean batch) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute("TRUNCATE bench_writes");
        }
        connection.setAutoCommit(false);
        long elapsed;
        try (var statement = connection.prepareStatement("INSERT INTO bench_writes VALUES (?, ?)")) {
            long start = System.nanoTime();
            for (int row = 0; row < WRITE_ROWS; row++) {
                statement.setInt(1, row);
                statement.setLong(2, 4L + row);
                if (batch) {
                    statement.addBatch();
                } else {
                    statement.executeUpdate();
                }
            }
            if (batch) {
                statement.executeBatch();
            }
            connection.commit();
            elapsed = System.nanoTime() - start;
        } catch (SQLException failure) {
            connection.rollback();
            throw failure;
        } finally {
            connection.setAutoCommit(true);
        }
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*), sum(quantity) FROM bench_writes")) {
            rows.next();
            if (rows.getInt(1) != WRITE_ROWS || rows.getLong(2) != 4L * WRITE_ROWS + WRITE_ROWS * (WRITE_ROWS - 1L) / 2L) {
                throw new IllegalStateException("Write strategies produced different data");
            }
        }
        return elapsed;
    }

    private static long read(Connection connection, int from, int to) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT id FROM bench_lookup WHERE component_id = ?")) {
            long start = System.nanoTime();
            for (int lookup = from; lookup < to; lookup++) {
                statement.setString(1, "C-" + lookup);
                try (var rows = statement.executeQuery()) {
                    int count = 0;
                    while (rows.next()) {
                        count++;
                    }
                    if (count != LOOKUP_ROWS / 10_000) {
                        throw new IllegalStateException("Unexpected lookup cardinality");
                    }
                }
            }
            return System.nanoTime() - start;
        }
    }
}
