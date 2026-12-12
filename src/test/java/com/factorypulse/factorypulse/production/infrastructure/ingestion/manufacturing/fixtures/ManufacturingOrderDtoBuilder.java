package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;

public final class ManufacturingOrderDtoBuilder {

    private String orderNumber = "PO-1042";
    private String productCode = "ENGINE-X100";
    private Integer units = 5;
    private String scheduledStart = "2027-01-15";
    private String urgency = "high";
    private String state = "planned";
    private Long revision = 1L;
    private String lastModified = "2026-12-09T14:00:00Z";

     public ManufacturingOrderDtoBuilder orderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
        return this;
    }

     public ManufacturingOrderDtoBuilder productCode(String productCode) {
        this.productCode = productCode;
        return this;
    }

     public ManufacturingOrderDtoBuilder units(Integer units) {
        this.units = units;
        return this;
    }

     public ManufacturingOrderDtoBuilder scheduledStart(String scheduledStart) {
        this.scheduledStart = scheduledStart;
        return this;
    }

     public ManufacturingOrderDtoBuilder urgency(String urgency) {
        this.urgency = urgency;
        return this;
    }

     public ManufacturingOrderDtoBuilder state(String state) {
        this.state = state;
        return this;
    }

     public ManufacturingOrderDtoBuilder revision(Long revision) {
        this.revision = revision;
        return this;
    }

     public ManufacturingOrderDtoBuilder lastModified(String lastModified) {
        this.lastModified = lastModified;
        return this;
    }

    public ManufacturingOrderDto build() {
        return new ManufacturingOrderDto(
                orderNumber,
                productCode,
                units,
                scheduledStart,
                urgency,
                state,
                revision,
                lastModified
        );
    }
}