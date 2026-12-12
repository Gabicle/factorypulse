package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ManufacturingOrderDto(

        @JsonProperty("order_number")
        String orderNumber,

        @JsonProperty("product_code")
        String productCode,

        Integer units,

        @JsonProperty("scheduled_start")
        String scheduledStart,

        String urgency,

        String state,

        Long revision,

        @JsonProperty("last_modified")
        String lastModified
) {
}