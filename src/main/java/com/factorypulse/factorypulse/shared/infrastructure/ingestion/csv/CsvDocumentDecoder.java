package com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class CsvDocumentDecoder {

    private static final CSVFormat FORMAT = CSVFormat.RFC4180
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setAllowMissingColumnNames(false)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private CsvDocumentDecoder() {
    }

    public static List<CsvRow> decode(
            String payload,
            List<String> expectedHeaders,
            String sourceName
    ) {
        Objects.requireNonNull(payload, "CSV payload must not be null");

        if (payload.isBlank()) {
            throw new CsvDecodingException(
                    "CSV payload must not be empty"
            );
        }

        if (payload.startsWith("\uFEFF")) {
            payload = payload.substring(1);
        }

        try (var parser = CSVParser.parse(payload, FORMAT)) {

            if (!parser.getHeaderNames().equals(expectedHeaders)) {
                throw new CsvDecodingException(
                        "Unexpected " + sourceName + " CSV headers"
                );
            }

            List<CsvRow> rows = new ArrayList<>();
            long recordNumber = 0;

            for (var record : parser.getRecords()) {
                rows.add(new CsvRow(
                        ++recordNumber,
                        record.toList()
                ));
            }

            return List.copyOf(rows);

        } catch (CsvDecodingException exception) {
            throw exception;

        } catch (IOException | UncheckedIOException
                 | IllegalArgumentException exception) {

            throw new CsvDecodingException(
                    "Unable to decode " + sourceName + " CSV",
                    exception
            );
        }
    }
}