package com.factorypulse.factorypulse.shared.infrastructure.persistence;

import com.factorypulse.factorypulse.shared.ingestion.IngestionRejection;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.Objects;

@Repository
public class JdbcIngestionRejectionRepository
        implements IngestionRejectionRepository {

    private final JdbcClient jdbcClient;

    public JdbcIngestionRejectionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
    }

    @Override
    @Transactional
    public void record(IngestionRejection rejection) {
        Objects.requireNonNull(rejection, "Rejection must not be null");

        jdbcClient.sql("""
                        INSERT INTO ingestion_rejections (
                            source_key,
                            sequence,
                            source_order_id,
                            category,
                            reason
                        )
                        VALUES (
                            :sourceKey,
                            :sequence,
                            :sourceOrderId,
                            :category,
                            :reason
                        )
                        ON CONFLICT (source_key, sequence) DO NOTHING
                        """)
                .param("sourceKey", rejection.feedKey().value())
                .param("sequence", rejection.sequence())
                .param("sourceOrderId", rejection.sourceOrderId(), Types.VARCHAR)
                .param("category", rejection.category().name())
                .param("reason", rejection.reason())
                .update();
    }
}