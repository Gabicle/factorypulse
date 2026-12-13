package com.factorypulse.factorypulse.quality.infrastructure.ingestion;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.zaxxer.hikari.HikariDataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        properties = "factorypulse.quality.enabled=true"
)
@ActiveProfiles("test")
@Import({
        PostgresTestConfiguration.class,
        QualitySourceTestConfiguration.class
})
class QualityDataSourceIntegrationTest {

    @Autowired
    private DataSource primaryDataSource;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    @Qualifier("qualityDataSource")
    private HikariDataSource qualityDataSource;

    @Test
    void shouldMaintainIndependentDataSources() {

        assertNotSame(
                primaryDataSource,
                qualityDataSource
        );

        String primaryDatabase = jdbcClient
                .sql("SELECT current_database()")
                .query(String.class)
                .single();

        String qualityDatabase = JdbcClient
                .create(qualityDataSource)
                .sql("SELECT current_database()")
                .query(String.class)
                .single();

        assertEquals(
                "factorypulse_test",
                primaryDatabase
        );

        assertEquals(
                "quality_source_test",
                qualityDatabase
        );
    }

    @Test
    void shouldApplyFlywayMigrationsOnlyToPrimaryDatabase() {

        boolean primaryTableExists = jdbcClient
                .sql("""
                        SELECT to_regclass(
                            'public.quality_inspections'
                        ) IS NOT NULL
                        """)
                .query(Boolean.class)
                .single();

        boolean externalFlywayTableExists = JdbcClient
                .create(qualityDataSource)
                .sql("""
                        SELECT to_regclass(
                            'public.flyway_schema_history'
                        ) IS NOT NULL
                        """)
                .query(Boolean.class)
                .single();

        assertTrue(primaryTableExists);
        assertFalse(externalFlywayTableExists);
    }

    @Test
    void shouldConfigureIndependentReadOnlyPool() {

        assertTrue(qualityDataSource.isReadOnly());

        assertEquals(
                3,
                qualityDataSource.getMaximumPoolSize()
        );

        assertEquals(
                "quality-source-pool",
                qualityDataSource.getPoolName()
        );
    }
}