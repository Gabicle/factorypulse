package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import java.time.OffsetDateTime;

public record QualityInspectionRow(
        String inspectionRef,
        String materialCode,
        Long inspectedUnits,
        Long failedUnits,
        OffsetDateTime inspectedAt,
        Long revision,
        OffsetDateTime lastModified
) {
}