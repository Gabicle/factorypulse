package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;

public sealed interface ManufacturingOrderIngestionResult
        permits ManufacturingOrderIngestionResult.Processed,
        ManufacturingOrderIngestionResult.Invalid {

    record Processed(
            ProductionOrderId orderId,
            ProductionOrderWriteOutcome outcome
    ) implements ManufacturingOrderIngestionResult {
    }

    record Invalid(
            String sourceOrderNumber,
            String reason
    ) implements ManufacturingOrderIngestionResult {
    }
}