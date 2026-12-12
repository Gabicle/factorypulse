package com.factorypulse.factorypulse.procurement.infrastructure.web;

import com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.PurchaseOrderBatchResult;
import com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.PurchaseOrderCsvIngestion;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDecodingException;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Profile("local")
@RestController
@RequestMapping("/api/procurement")
public class PurchaseOrderIngestionController {

    private final PurchaseOrderCsvIngestion ingestion;

    public PurchaseOrderIngestionController(
            PurchaseOrderCsvIngestion ingestion
    ) {
        this.ingestion = ingestion;
    }

    @PostMapping(value = "/import", consumes = "text/csv")
    public PurchaseOrderBatchResult importPurchaseOrders(
            @RequestBody String payload
    ) {
        return ingestion.ingest(payload);
    }

    @ExceptionHandler(CsvDecodingException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCsv(
            CsvDecodingException exception
    ) {
        return ResponseEntity.badRequest()
                .body(Map.of("error", exception.getMessage()));
    }
}