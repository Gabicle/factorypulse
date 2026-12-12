package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.Objects;

@ConfigurationProperties(prefix = "factorypulse.manufacturing")
public record ManufacturingProperties(
        URI baseUrl,
        int connectTimeoutMs,
        int readTimeoutMs,
        Synchronization synchronization
) {

    public ManufacturingProperties {
        Objects.requireNonNull(baseUrl, "Base URL must not be null");
        Objects.requireNonNull(synchronization,
                "Synchronization settings must not be null");

        if (baseUrl.getHost() == null
                || !("http".equalsIgnoreCase(baseUrl.getScheme())
                || "https".equalsIgnoreCase(baseUrl.getScheme()))) {
            throw new IllegalArgumentException(
                    "Base URL must be a valid HTTP or HTTPS URL"
            );
        }

        if (connectTimeoutMs <= 0 || readTimeoutMs <= 0) {
            throw new IllegalArgumentException(
                    "HTTP timeouts must be positive"
            );
        }
    }

    public record Synchronization(
            SynchronizationMode mode,
            String sourceKey,
            int pageSize
    ) {

        public Synchronization {
            Objects.requireNonNull(mode, "Synchronization mode must not be null");

            sourceKey = new IngestionFeedKey(sourceKey).value();

            if (pageSize < 1 || pageSize > 100) {
                throw new IllegalArgumentException(
                        "Page size must be between 1 and 100"
                );
            }
        }
    }

    public enum SynchronizationMode {
        FULL,
        INCREMENTAL
    }
}