package com.factorypulse.factorypulse.production.infrastructure.persistence;

import com.factorypulse.factorypulse.PostgresTestConfiguration;
import com.factorypulse.factorypulse.production.application.port.BillOfMaterialsRepository;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.BomLine;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfiguration.class)
@Transactional
class JdbcBillOfMaterialsRepositoryTest {

    @Autowired
    private BillOfMaterialsRepository repository;

    @Test
    void shouldReplaceTheCompleteBillOfMaterials() {
        var product = new ProductId("BOM-PRODUCT");
        assertTrue(repository.findByProductId(product).isEmpty());

        var original = new BillOfMaterials(product, List.of(
                new BomLine(new ComponentId("BEARING"), 4),
                new BomLine(new ComponentId("VALVE"), 2)
        ));
        repository.replace(original);
        assertEquals(original, repository.findByProductId(product).orElseThrow());

        var replacement = new BillOfMaterials(product, List.of(new BomLine(new ComponentId("VALVE"), 3)));
        repository.replace(replacement);
        assertEquals(replacement, repository.findByProductId(product).orElseThrow());
    }
}
