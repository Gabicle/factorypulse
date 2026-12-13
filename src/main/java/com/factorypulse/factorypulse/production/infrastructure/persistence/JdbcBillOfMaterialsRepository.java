package com.factorypulse.factorypulse.production.infrastructure.persistence;

import com.factorypulse.factorypulse.production.application.port.BillOfMaterialsRepository;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.BomLine;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
class JdbcBillOfMaterialsRepository implements BillOfMaterialsRepository {

    private final JdbcClient jdbc;

    JdbcBillOfMaterialsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<BillOfMaterials> findByProductId(ProductId productId) {
        var lines = jdbc.sql("""
                SELECT component_id, quantity_per_product
                FROM bill_of_materials_lines
                WHERE product_id = :productId
                ORDER BY component_id
                """)
                .param("productId", productId.value())
                .query((row, index) -> new BomLine(new ComponentId(row.getString("component_id")),
                        row.getInt("quantity_per_product")))
                .list();
        return lines.isEmpty() ? Optional.empty() : Optional.of(new BillOfMaterials(productId, lines));
    }

    @Override
    @Transactional
    public void replace(BillOfMaterials billOfMaterials) {
        var productId = billOfMaterials.productId().value();
        // Lock the product row for the duration of a replacement, including the first write.
        jdbc.sql("""
                INSERT INTO bills_of_materials (product_id) VALUES (:productId)
                ON CONFLICT (product_id) DO UPDATE SET product_id = EXCLUDED.product_id
                """).param("productId", productId).update();
        jdbc.sql("DELETE FROM bill_of_materials_lines WHERE product_id = :productId")
                .param("productId", productId).update();
        for (var line : billOfMaterials.lines()) {
            jdbc.sql("""
                    INSERT INTO bill_of_materials_lines (product_id, component_id, quantity_per_product)
                    VALUES (:productId, :componentId, :quantity)
                    """)
                    .param("productId", productId)
                    .param("componentId", line.componentId().value())
                    .param("quantity", line.quantityPerProduct())
                    .update();
        }
    }
}
