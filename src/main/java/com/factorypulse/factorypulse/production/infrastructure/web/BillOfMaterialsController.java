package com.factorypulse.factorypulse.production.infrastructure.web;

import com.factorypulse.factorypulse.production.application.port.BillOfMaterialsRepository;
import com.factorypulse.factorypulse.production.domain.BillOfMaterials;
import com.factorypulse.factorypulse.production.domain.BomLine;
import com.factorypulse.factorypulse.shared.domain.ComponentId;
import com.factorypulse.factorypulse.shared.domain.ProductId;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@Profile("local")
@RequestMapping("/api/production/bills-of-materials")
class BillOfMaterialsController {

    private final BillOfMaterialsRepository repository;

    BillOfMaterialsController(BillOfMaterialsRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/{productId}")
    List<Line> find(@PathVariable String productId) {
        return repository.findByProductId(new ProductId(productId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
                .lines().stream()
                .map(line -> new Line(line.componentId().value(), line.quantityPerProduct()))
                .toList();
    }

    @PutMapping("/{productId}")
    void replace(@PathVariable String productId, @RequestBody List<Line> lines) {
        if (lines == null || lines.stream().anyMatch(line -> line == null || line.componentId() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected BOM lines with component IDs");
        }
        BillOfMaterials bom;
        try {
            bom = new BillOfMaterials(new ProductId(productId), lines.stream()
                    .map(line -> new BomLine(new ComponentId(line.componentId()), line.quantityPerProduct()))
                    .toList());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
        repository.replace(bom);
    }

    record Line(String componentId, int quantityPerProduct) {
    }
}
