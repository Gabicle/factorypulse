package com.factorypulse.factorypulse.quality.infrastructure.persistence;

import com.factorypulse.factorypulse.quality.application.port.QualityInspectionRepository;
import com.factorypulse.factorypulse.quality.application.port.QualityInspectionWriteOutcome;
import com.factorypulse.factorypulse.quality.domain.QualityInspection;
import com.factorypulse.factorypulse.quality.domain.QualityInspectionId;
import com.factorypulse.factorypulse.shared.domain.ComponentId;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class JdbcQualityInspectionRepository
        implements QualityInspectionRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id,
                   component_id,
                   inspected_quantity,
                   rejected_quantity,
                   inspected_at,
                   source_version,
                   source_updated_at
            FROM quality_inspections
            """;

    private final JdbcClient jdbcClient;

    public JdbcQualityInspectionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    public Optional<QualityInspection> findById(
            QualityInspectionId id
    ) {
        Objects.requireNonNull(id, "Inspection ID must not be null");

        return jdbcClient.sql(SELECT_COLUMNS + """
                        WHERE id = :id
                        """)
                .param("id", id.value())
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public List<QualityInspection> findByComponentId(
            ComponentId componentId
    ) {
        Objects.requireNonNull(
                componentId,
                "Component ID must not be null"
        );

        return List.copyOf(
                jdbcClient.sql(SELECT_COLUMNS + """
                                WHERE component_id = :componentId
                                ORDER BY inspected_at DESC, id
                                """)
                        .param("componentId", componentId.value())
                        .query((rs, rowNum) -> mapRow(rs))
                        .list()
        );
    }

    @Override
    @Transactional
    public QualityInspectionWriteOutcome applySnapshot(
            QualityInspection inspection
    ) {
        Objects.requireNonNull(
                inspection,
                "Inspection must not be null"
        );

        validateTimestampPrecision(inspection);

        if (upsertIfNewer(inspection)) {
            return QualityInspectionWriteOutcome.APPLIED;
        }

        var existing = findById(inspection.id())
                .orElseThrow(() -> new IllegalStateException(
                        "Inspection missing after rejected upsert"
                ));

        if (existing.sourceVersion() > inspection.sourceVersion()) {
            return QualityInspectionWriteOutcome.STALE;
        }

        if (existing.equals(inspection)) {
            return QualityInspectionWriteOutcome.DUPLICATE;
        }

        return QualityInspectionWriteOutcome.CONFLICT;
    }

    private boolean upsertIfNewer(QualityInspection inspection) {
        int affectedRows = jdbcClient.sql("""
                        INSERT INTO quality_inspections (
                            id,
                            component_id,
                            inspected_quantity,
                            rejected_quantity,
                            inspected_at,
                            source_version,
                            source_updated_at
                        )
                        VALUES (
                            :id,
                            :componentId,
                            :inspectedQuantity,
                            :rejectedQuantity,
                            :inspectedAt,
                            :sourceVersion,
                            :sourceUpdatedAt
                        )
                        ON CONFLICT (id)
                        DO UPDATE SET
                            component_id = EXCLUDED.component_id,
                            inspected_quantity = EXCLUDED.inspected_quantity,
                            rejected_quantity = EXCLUDED.rejected_quantity,
                            inspected_at = EXCLUDED.inspected_at,
                            source_version = EXCLUDED.source_version,
                            source_updated_at = EXCLUDED.source_updated_at
                        WHERE EXCLUDED.source_version >
                              quality_inspections.source_version
                        """)
                .param("id", inspection.id().value())
                .param("componentId", inspection.componentId().value())
                .param("inspectedQuantity", inspection.inspectedQuantity())
                .param("rejectedQuantity", inspection.rejectedQuantity())
                .param(
                        "inspectedAt",
                        inspection.inspectedAt().atOffset(ZoneOffset.UTC)
                )
                .param("sourceVersion", inspection.sourceVersion())
                .param(
                        "sourceUpdatedAt",
                        inspection.sourceUpdatedAt().atOffset(ZoneOffset.UTC)
                )
                .update();

        return affectedRows == 1;
    }

    private void validateTimestampPrecision(
            QualityInspection inspection
    ) {
        if (inspection.inspectedAt().getNano() % 1_000 != 0
                || inspection.sourceUpdatedAt().getNano() % 1_000 != 0) {

            throw new IllegalArgumentException(
                    "Inspection timestamps must have microsecond precision or less"
            );
        }
    }

    private QualityInspection mapRow(ResultSet rs)
            throws SQLException {

        return new QualityInspection(
                new QualityInspectionId(rs.getString("id")),
                new ComponentId(rs.getString("component_id")),
                rs.getLong("inspected_quantity"),
                rs.getLong("rejected_quantity"),
                rs.getObject("inspected_at", OffsetDateTime.class)
                        .toInstant(),
                rs.getLong("source_version"),
                rs.getObject("source_updated_at", OffsetDateTime.class)
                        .toInstant()
        );
    }
}