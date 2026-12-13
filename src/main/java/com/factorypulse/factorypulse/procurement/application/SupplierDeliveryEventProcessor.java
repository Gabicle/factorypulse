package com.factorypulse.factorypulse.procurement.application;

import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryEstimateRepository;
import com.factorypulse.factorypulse.procurement.application.port.SupplierDeliveryInboxRepository;
import com.factorypulse.factorypulse.procurement.domain.SupplierDeliveryEvent;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
public class SupplierDeliveryEventProcessor {

    private final SupplierDeliveryInboxRepository inboxRepository;

    private final SupplierDeliveryEstimateRepository estimateRepository;

    public SupplierDeliveryEventProcessor(
            SupplierDeliveryInboxRepository inboxRepository,
            SupplierDeliveryEstimateRepository estimateRepository
    ) {
        this.inboxRepository = Objects.requireNonNull(inboxRepository);
        this.estimateRepository = Objects.requireNonNull(estimateRepository);
    }

    @Transactional
    public SupplierDeliveryEventProcessingResult process(
            SupplierDeliveryEvent event
    ) {
        Objects.requireNonNull(event);

        if (!inboxRepository.registerIfAbsent(event)) {
            return handleExistingEvent(event);
        }

        var outcome = estimateRepository.applySnapshot(
                event.estimate()
        );

        inboxRepository.markProcessed(
                event.eventId(),
                outcome
        );

        return new SupplierDeliveryEventProcessingResult.Processed(
                outcome
        );
    }

    private SupplierDeliveryEventProcessingResult handleExistingEvent(
            SupplierDeliveryEvent incoming
    ) {
        var existing = inboxRepository.findById(
                incoming.eventId()
        ).orElseThrow(() -> new IllegalStateException(
                "Inbox event missing after rejected registration"
        ));

        var originalOutcome = existing.outcome()
                .orElseThrow(() -> new IllegalStateException(
                        "Unexpected pending inbox event: "
                                + incoming.eventId()
                ));

        if (!existing.event().equals(incoming)) {
            return new SupplierDeliveryEventProcessingResult
                    .EventIdConflict(incoming.eventId());
        }

        return new SupplierDeliveryEventProcessingResult.DuplicateEvent(
                originalOutcome
        );
    }
}