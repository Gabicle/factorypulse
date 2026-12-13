package com.factorypulse.factorypulse.procurement.application.port;

import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;

import java.util.Optional;
import java.util.UUID;

public interface SupplierDeliveryInboxRepository {

    boolean registerIfAbsent(SupplierDeliveryEvent event);

    Optional<SupplierDeliveryInboxEntry> findById(UUID eventId);

    void markProcessed(
            UUID eventId,
            SupplierDeliveryWriteOutcome outcome
    );
}