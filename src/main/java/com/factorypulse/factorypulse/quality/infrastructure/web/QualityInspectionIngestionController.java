package com.factorypulse.factorypulse.quality.infrastructure.web;

import com.factorypulse.factorypulse.quality.infrastructure.ingestion.QualityInspectionBatchResult;
import com.factorypulse.factorypulse.quality.infrastructure.ingestion.QualityInspectionIngestion;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@Profile("local")
@RestController
@RequestMapping("/api/quality")
@ConditionalOnProperty(
        prefix = "factorypulse.quality",
        name = "enabled",
        havingValue = "true"
)
public class QualityInspectionIngestionController {

    private final QualityInspectionIngestion ingestion;

    public QualityInspectionIngestionController(
            QualityInspectionIngestion ingestion
    ) {
        this.ingestion = ingestion;
    }

    @PostMapping("/synchronize")
    public QualityInspectionBatchResult synchronize() {
        return ingestion.synchronize();
    }
}