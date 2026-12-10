package com.factorypulse.factorypulse.production.infrastructure.web;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderSynchronization;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingSynchronizationAlreadyInProgressException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Map;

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

    @ExceptionHandler(
            ManufacturingSynchronizationAlreadyInProgressException.class
    )
    public ResponseEntity<Map<String, String>> handleSynchronizationInProgress(
            ManufacturingSynchronizationAlreadyInProgressException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(Map.of("error", exception.getMessage()));
    }
}