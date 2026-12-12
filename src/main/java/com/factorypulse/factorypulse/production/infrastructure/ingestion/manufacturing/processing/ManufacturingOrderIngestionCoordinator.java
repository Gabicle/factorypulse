package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public final class ManufacturingOrderIngestionCoordinator {

    private final ManufacturingOrderMapper mapper;
    private final ProductionOrderRepository repository;

    public ManufacturingOrderIngestionCoordinator(
            ManufacturingOrderMapper mapper,
            ProductionOrderRepository repository
    ) {
        this.mapper = Objects.requireNonNull(mapper);
        this.repository = Objects.requireNonNull(repository);
    }

    public ManufacturingOrderIngestionResult ingest(
            ManufacturingOrderDto dto
    ) {
        if (dto == null) {
            return new ManufacturingOrderIngestionResult.Invalid(
                    null,
                    "Manufacturing order must not be null"
            );
        }

        ProductionOrder order;

        try {
            order = mapper.map(dto);
        } catch (IllegalArgumentException exception) {
            return new ManufacturingOrderIngestionResult.Invalid(
                    dto.orderNumber(),
                    exception.getMessage()
            );
        }

        var outcome = repository.applySnapshot(order);

        return new ManufacturingOrderIngestionResult.Processed(
                order.id(),
                outcome
        );
    }
}