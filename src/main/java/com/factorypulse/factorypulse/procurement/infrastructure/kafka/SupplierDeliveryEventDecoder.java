package com.factorypulse.factorypulse.procurement.infrastructure.kafka;

import com.factorypulse.factorypulse.procurement.domain.PurchaseOrderId;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEstimate;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;
import com.factorypulse.factorypulse.procurement.domain.SupplierId;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

final class SupplierDeliveryEventDecoder {

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .build();

    SupplierDeliveryEvent decode(String key, String payload) {
        if (payload == null) {
            throw new IllegalArgumentException("Expected supplier event payload");
        }

        try {
            var json = mapper.readTree(payload);
            if (!json.isObject()) {
                throw new IllegalArgumentException("Expected supplier event JSON object");
            }
            if (!"DELIVERY_DATE_UPDATED".equals(requiredText(json, "event_type"))) {
                throw new IllegalArgumentException("Unsupported supplier event type");
            }

            var orderId = new PurchaseOrderId(requiredText(json, "purchase_order_id"));
            if (!orderId.value().equals(key)) {
                throw new IllegalArgumentException("Message key must match purchase order ID");
            }

            var revision = json.path("supplier_revision");
            if (!revision.isIntegralNumber() || !revision.canConvertToLong()) {
                throw new IllegalArgumentException("Expected integer supplier_revision");
            }
            var eventIdText = requiredText(json, "event_id");
            var eventId = UUID.fromString(eventIdText);
            if (!eventId.toString().equalsIgnoreCase(eventIdText)) {
                throw new IllegalArgumentException("Expected canonical event_id UUID");
            }

            return new SupplierDeliveryEvent(eventId, new SupplierDeliveryEstimate(
                    orderId,
                    new SupplierId(requiredText(json, "supplier_id")),
                    LocalDate.parse(requiredText(json, "expected_delivery_date")),
                    revision.longValue(),
                    Instant.parse(requiredText(json, "occurred_at")).truncatedTo(ChronoUnit.MICROS)
            ));
        } catch (JacksonException | DateTimeParseException exception) {
            throw new IllegalArgumentException("Invalid supplier event payload", exception);
        }
    }

    private String requiredText(JsonNode json, String field) {
        var value = json.path(field);
        if (!value.isString() || value.stringValue().isBlank()) {
            throw new IllegalArgumentException("Expected nonblank " + field);
        }
        return value.stringValue();
    }
}
