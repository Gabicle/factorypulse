package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

final class ManufacturingOrderDtoBuilder {

    private String orderNumber = "PO-1042";
    private String productCode = "ENGINE-X100";
    private Integer units = 5;
    private String scheduledStart = "2027-01-15";
    private String urgency = "high";
    private String state = "planned";
    private Long revision = 1L;
    private String lastModified = "2026-12-09T14:00:00Z";

    ManufacturingOrderDtoBuilder orderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
        return this;
    }

    ManufacturingOrderDtoBuilder productCode(String productCode) {
        this.productCode = productCode;
        return this;
    }

    ManufacturingOrderDtoBuilder units(Integer units) {
        this.units = units;
        return this;
    }

    ManufacturingOrderDtoBuilder scheduledStart(String scheduledStart) {
        this.scheduledStart = scheduledStart;
        return this;
    }

    ManufacturingOrderDtoBuilder urgency(String urgency) {
        this.urgency = urgency;
        return this;
    }

    ManufacturingOrderDtoBuilder state(String state) {
        this.state = state;
        return this;
    }

    ManufacturingOrderDtoBuilder revision(Long revision) {
        this.revision = revision;
        return this;
    }

    ManufacturingOrderDtoBuilder lastModified(String lastModified) {
        this.lastModified = lastModified;
        return this;
    }

    ManufacturingOrderDto build() {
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