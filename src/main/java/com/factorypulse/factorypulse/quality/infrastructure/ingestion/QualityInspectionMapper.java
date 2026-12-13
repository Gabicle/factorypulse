package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import com.factorypulse.factorypulse.quality.domain.QualityInspection;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.springframework.stereotype.Component;

@Component
public class QualityInspectionMapper {

    public QualityInspection map(QualityInspectionRow row) {

        if (row == null) {
            throw new IllegalArgumentException(
                    "Inspection row must not be null"
            );
        }

        if (row.inspectedUnits() == null
                || row.failedUnits() == null
                || row.revision() == null
                || row.inspectedAt() == null
                || row.lastModified() == null) {

            throw new IllegalArgumentException(
                    "Inspection contains missing required values"
            );
        }

        return new QualityInspection(
                new QualityInspectionId(row.inspectionRef()),
                new ComponentId(row.materialCode()),
                row.inspectedUnits(),
                row.failedUnits(),
                row.inspectedAt().toInstant(),
                row.revision(),
                row.lastModified().toInstant()
        );
    }
}