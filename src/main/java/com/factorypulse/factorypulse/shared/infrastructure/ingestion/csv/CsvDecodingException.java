package com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv;

public final class CsvDecodingException
        extends IllegalArgumentException {

    public CsvDecodingException(String message) {
        super(message);
    }

    public CsvDecodingException(String message, Throwable cause) {
        super(message, cause);
    }
}