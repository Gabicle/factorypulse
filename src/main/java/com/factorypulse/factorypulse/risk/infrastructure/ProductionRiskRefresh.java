package com.factorypulse.factorypulse.risk.infrastructure;

import com.factorypulse.factorypulse.risk.application.ProductionRiskAssessmentService;
import com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

@Service
class ProductionRiskRefresh {

    private final ProductionRiskAssessmentService service;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    ProductionRiskRefresh(ProductionRiskAssessmentService service, JdbcClient jdbc, JsonMapper json) {
        this.service = service;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public List<ProductionRiskAssessment> refresh() {
        // A concurrent refresh using an older snapshot will fail at this write and can be retried.
        jdbc.sql("UPDATE production_risk_refresh_lock SET id = TRUE WHERE id = TRUE").update();
        var assessments = service.assess();
        for (var assessment : assessments) {
            save(assessment);
        }
        jdbc.sql("""
                DELETE FROM production_risk_assessments AS assessment
                USING production_orders AS production
                WHERE assessment.order_id = production.id AND production.status <> 'PLANNED'
                """).update();
        return assessments;
    }

    List<JsonNode> current() {
        return jdbc.sql("SELECT assessment::text FROM production_risk_assessments ORDER BY order_id")
                .query((row, index) -> json.readTree(row.getString(1)))
                .list();
    }

    private void save(ProductionRiskAssessment assessment) {
        String orderId = assessment.orderId().value();
        var payload = json.writeValueAsString(assessment);
        int updated = jdbc.sql("""
                INSERT INTO production_risk_assessments (order_id, assessment)
                VALUES (:orderId, CAST(:assessment AS jsonb))
                ON CONFLICT (order_id) DO UPDATE
                SET assessment = EXCLUDED.assessment, assessed_at = CURRENT_TIMESTAMP
                WHERE production_risk_assessments.assessment IS DISTINCT FROM EXCLUDED.assessment
                """).param("orderId", orderId).param("assessment", payload).update();
        if (updated == 1) {
            var id = UUID.randomUUID();
            var event = new RiskChanged(id, "PRODUCTION_RISK_CHANGED", orderId, assessment);
            jdbc.sql("""
                    INSERT INTO production_risk_outbox (event_id, order_id, payload)
                    VALUES (:eventId, :orderId, CAST(:payload AS jsonb))
                    """)
                    .param("eventId", id)
                    .param("orderId", orderId)
                    .param("payload", json.writeValueAsString(event))
                    .update();
        }
    }

    record RiskChanged(UUID eventId, String eventType, String orderId, ProductionRiskAssessment assessment) {
    }
}
