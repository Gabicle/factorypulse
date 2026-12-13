package com.factorypulse.factorypulse.risk.infrastructure;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.factorypulse.factorypulse.risk.domain.ProductionRiskAssessment;
import tools.jackson.databind.JsonNode;

import java.util.List;

@RestController
@Profile("local")
@RequestMapping("/api/production/risks")
class ProductionRiskController {

    private final ProductionRiskRefresh refresh;

    ProductionRiskController(ProductionRiskRefresh refresh) {
        this.refresh = refresh;
    }

    @GetMapping
    List<JsonNode> current() {
        return refresh.current();
    }

    @PostMapping("/refresh")
    List<ProductionRiskAssessment> refresh() {
        return refresh.refresh();
    }
}
