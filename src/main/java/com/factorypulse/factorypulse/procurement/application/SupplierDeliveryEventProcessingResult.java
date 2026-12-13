package com.factorypulse.factorypulse.procurement.application;

import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryWriteOutcome;

import java.util.Objects;
import java.util.UUID;

public sealed interface SupplierDeliveryEventProcessingResult
        permits SupplierDeliveryEventProcessingResult.Processed,
        SupplierDeliveryEventProcessingResult.DuplicateEvent,
        SupplierDeliveryEventProcessingResult.EventIdConflict {

    record Processed(
            SupplierDeliveryWriteOutcome outcome
    ) implements SupplierDeliveryEventProcessingResult {

        public Processed {
            Objects.requireNonNull(outcome);
        }
    }

    record DuplicateEvent(
            SupplierDeliveryWriteOutcome originalOutcome
    ) implements SupplierDeliveryEventProcessingResult {

        public DuplicateEvent {
            Objects.requireNonNull(originalOutcome);
        }
    }

    record EventIdConflict(
            UUID eventId
    ) implements SupplierDeliveryEventProcessingResult {

        public EventIdConflict {
            Objects.requireNonNull(eventId);
        }
    }
}