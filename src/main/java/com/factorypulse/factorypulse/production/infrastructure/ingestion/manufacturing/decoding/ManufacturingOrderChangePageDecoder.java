package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public final class ManufacturingOrderChangePageDecoder {

    private final ObjectMapper objectMapper;
    private final ManufacturingOrderJsonDecoder orderDecoder;

    public ManufacturingOrderChangePageDecoder(
            ObjectMapper objectMapper,
            ManufacturingOrderJsonDecoder orderDecoder
    ) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.orderDecoder = Objects.requireNonNull(orderDecoder);
    }

    public ManufacturingOrderChangePage decode(
            String payload,
            long after,
            int limit
    ) {

        Objects.requireNonNull(payload, "Payload must not be null");

        if (after < 0 || limit <= 0) {
            throw new IllegalArgumentException(
                    "Invalid requested sequence or page size"
            );
        }

        JsonNode root = objectMapper.readTree(payload);

        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(
                    "Change page must be a JSON object"
            );
        }

        long nextSequence = readSequence(
                root.path("next_sequence"),
                "next_sequence"
        );

        JsonNode changesNode = root.path("changes");

        if (!changesNode.isArray()) {
            throw new IllegalArgumentException(
                    "Changes must be a JSON array"
            );
        }

        if (changesNode.size() > limit) {
            throw new IllegalArgumentException(
                    "Response exceeds requested page size"
            );
        }

        List<ManufacturingOrderChange> changes =
                new ArrayList<>();

        long previousSequence = after;

        for (JsonNode changeNode : changesNode) {

            if (!changeNode.isObject()) {
                throw new IllegalArgumentException(
                        "Change must be a JSON object"
                );
            }

            long sequence = readSequence(
                    changeNode.path("sequence"),
                    "sequence"
            );

            if (sequence <= previousSequence) {
                throw new IllegalArgumentException(
                        "Change sequences must be strictly increasing"
                );
            }

            var result = orderDecoder.decodeRecord(
                    changeNode.path("order")
            );

            changes.add(
                    new ManufacturingOrderChange(sequence, result)
            );

            previousSequence = sequence;
        }

        if (nextSequence != previousSequence) {
            throw new IllegalArgumentException(
                    "Next sequence does not match last returned sequence"
            );
        }

        return new ManufacturingOrderChangePage(
                nextSequence,
                changes
        );
    }

    private long readSequence(JsonNode node, String fieldName) {

        if (!node.isIntegralNumber()) {
            throw new IllegalArgumentException(
                    fieldName + " must be an integer"
            );
        }

        long value = node.longValue(-1L);

        if (value < 0) {
            throw new IllegalArgumentException(
                    fieldName + " must be a non-negative long"
            );
        }

        return value;
    }
}