package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.OffsetDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(
        prefix = "factorypulse.quality",
        name = "enabled",
        havingValue = "true"
)
public class QualitySourceReader {

    private final JdbcClient jdbcClient;

    public QualitySourceReader(
            @Qualifier("qualityDataSource")
            DataSource dataSource
    ) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    public List<QualityInspectionRow> readAll() {
        return List.copyOf(
                jdbcClient.sql("""
                                SELECT inspection_ref,
                                       material_code,
                                       inspected_units,
                                       failed_units,
                                       inspected_at,
                                       revision,
                                       last_modified
                                FROM inspection_results
                                ORDER BY inspection_ref
                                """)
                        .query((rs, rowNum) ->
                                new QualityInspectionRow(
                                        rs.getString("inspection_ref"),
                                        rs.getString("material_code"),
                                        rs.getObject("inspected_units", Long.class),
                                        rs.getObject("failed_units", Long.class),
                                        rs.getObject(
                                                "inspected_at",
                                                OffsetDateTime.class
                                        ),
                                        rs.getObject("revision", Long.class),
                                        rs.getObject(
                                                "last_modified",
                                                OffsetDateTime.class
                                        )
                                )
                        )
                        .list()
        );
    }
}