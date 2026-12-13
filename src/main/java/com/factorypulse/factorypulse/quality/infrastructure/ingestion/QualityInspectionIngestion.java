package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.quality.domain.QualityInspection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(
        prefix = "factorypulse.quality",
        name = "enabled",
        havingValue = "true"
)
public class QualityInspectionIngestion {

    private static final Logger log =
            LoggerFactory.getLogger(QualityInspectionIngestion.class);

    private final QualitySourceReader sourceReader;
    private final QualityInspectionMapper mapper;
    private final QualityInspectionRepository repository;

    public QualityInspectionIngestion(
            QualitySourceReader sourceReader,
            QualityInspectionMapper mapper,
            QualityInspectionRepository repository
    ) {
        this.sourceReader = sourceReader;
        this.mapper = mapper;
        this.repository = repository;
    }

    public QualityInspectionBatchResult synchronize() {

        var rows = sourceReader.readAll();

        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        for (var row : rows) {
            QualityInspection inspection;

            try {
                inspection = mapper.map(row);
            } catch (IllegalArgumentException exception) {
                invalid++;

                log.warn(
                        "Invalid quality inspection {}: {}",
                        row.inspectionRef(),
                        exception.getMessage()
                );

                continue;
            }

            var outcome = repository.applySnapshot(inspection);

            switch (outcome) {
                case APPLIED -> applied++;
                case STALE -> stale++;
                case DUPLICATE -> duplicate++;
                case CONFLICT -> {
                    conflict++;

                    log.warn(
                            "Conflicting quality inspection: id={}, version={}",
                            inspection.id().value(),
                            inspection.sourceVersion()
                    );
                }
            }
        }

        return new QualityInspectionBatchResult(
                applied,
                stale,
                duplicate,
                conflict,
                invalid
        );
    }
}