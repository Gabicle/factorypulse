package com.factorypulse.factorypulse.production.infrastructure.web;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("local")
@RestController
@RequestMapping("/api/manufacturing")
public class ManufacturingSynchronizationController {

    private final ManufacturingOrderSynchronization synchronization;

    public ManufacturingSynchronizationController(
            ManufacturingOrderSynchronization synchronization
    ) {
        this.synchronization = synchronization;
    }

    @PostMapping("/synchronize")
    public ManufacturingOrderBatchResult synchronize() {
        return synchronization.synchronize();
    }
}