package com.factorypulse.factorypulse.quality.domain;

import com.factorypulse.factorypulse.shared.domain.IdentifierNormalizer;

public record QualityInspectionId(String value) {

    public QualityInspectionId {
        value = IdentifierNormalizer.normalize(
                value, "Quality inspection ID"
        );
    }
}