package com.factorypulse.factorypulse.quality.application.port;

import com.factorypulse.factorypulse.quality.domain.QualityInspection;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import java.util.List;
import java.util.Optional;

public interface QualityInspectionRepository {

    Optional<QualityInspection> findById(QualityInspectionId id);

    List<QualityInspection> findByComponentId(ComponentId componentId);

    QualityInspectionWriteOutcome applySnapshot(
            QualityInspection inspection
    );
}