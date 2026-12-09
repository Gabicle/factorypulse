package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class ManufacturingOrderJsonDecoder {

    private final ObjectMapper objectMapper;

    public ManufacturingOrderJsonDecoder(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    public List<ManufacturingOrderDecodingResult> decode(String payload) {
        Objects.requireNonNull(payload, "Payload must not be null");

        JsonNode root = objectMapper.readTree(payload);

        if (root == null || !root.isArray()) {
            throw new IllegalArgumentException(
                    "Manufacturing payload must be a JSON array"
            );
        }

        List<ManufacturingOrderDecodingResult> results =
                new ArrayList<>();

        for (JsonNode node : root) {
            results.add(decodeRecord(node));
        }

        return List.copyOf(results);
    }

    private ManufacturingOrderDecodingResult decodeRecord(JsonNode node) {

        if (!node.isObject()) {
            return new ManufacturingOrderDecodingResult.Invalid(
                    null,
                    "Manufacturing record must be a JSON object"
            );
        }

        String sourceOrderNumber =
                node.path("order_number").stringValue(null);

        try {
            var order = objectMapper.treeToValue(
                    node,
                    ManufacturingOrderDto.class
            );

            return new ManufacturingOrderDecodingResult.Decoded(order);

        } catch (MismatchedInputException | InputCoercionException exception) {
            return new ManufacturingOrderDecodingResult.Invalid(
                    sourceOrderNumber,
                    exception.getOriginalMessage()
            );
        }
    }
}