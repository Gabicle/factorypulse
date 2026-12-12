package com.factorypulse.factorypulse.inventory.infrastructure.web;

import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.InventoryBatchResult;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.InventoryCsvIngestion;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding.InventoryCsvDecodingException;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Profile("local")
@RestController
@RequestMapping("/api/inventory")
public class InventoryIngestionController {

    private final InventoryCsvIngestion ingestion;

    public InventoryIngestionController(
            InventoryCsvIngestion ingestion
    ) {
        this.ingestion = ingestion;
    }

    @PostMapping(
            value = "/import",
            consumes = "text/csv"
    )
    public InventoryBatchResult importInventory(
            @RequestBody String payload
    ) {
        return ingestion.ingest(payload);
    }

    @ExceptionHandler(InventoryCsvDecodingException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCsv(
            InventoryCsvDecodingException exception
    ) {
        return ResponseEntity.badRequest()
                .body(Map.of("error", exception.getMessage()));
    }
}