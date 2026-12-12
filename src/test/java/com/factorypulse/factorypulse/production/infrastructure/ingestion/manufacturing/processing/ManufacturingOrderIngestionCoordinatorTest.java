package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderRepository;
import com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome;
import com.factorypulse.factorypulse.production.domain.ProductionOrder;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ManufacturingOrderIngestionCoordinatorTest {

    private final ManufacturingOrderMapper mapper =
            new ManufacturingOrderMapper();

    private final ProductionOrderRepository repository =
            mock(ProductionOrderRepository.class);

    private final ManufacturingOrderIngestionCoordinator coordinator =
            new ManufacturingOrderIngestionCoordinator(mapper, repository);

    @ParameterizedTest
    @EnumSource(ProductionOrderWriteOutcome.class)
    void shouldReturnRepositoryOutcome(
            ProductionOrderWriteOutcome outcome
    ) {
        var dto = manufacturingOrder(5);
        var expectedOrder = mapper.map(dto);

        when(repository.applySnapshot(expectedOrder))
                .thenReturn(outcome);

        var result = coordinator.ingest(dto);

        assertEquals(
                new ManufacturingOrderIngestionResult.Processed(
                        expectedOrder.id(),
                        outcome
                ),
                result
        );

        verify(repository).applySnapshot(expectedOrder);
    }

    @Test
    void shouldRejectInvalidRecordWithoutCallingRepository() {
        var dto = manufacturingOrder(-5);

        var result = coordinator.ingest(dto);

        var invalid = assertInstanceOf(
                ManufacturingOrderIngestionResult.Invalid.class,
                result
        );

        assertEquals("PO-1042", invalid.sourceOrderNumber());
        assertFalse(invalid.reason().isBlank());

        verifyNoInteractions(repository);
    }

    @Test
    void shouldRejectNullDtoWithoutCallingRepository() {
        var result = coordinator.ingest(null);

        var invalid = assertInstanceOf(
                ManufacturingOrderIngestionResult.Invalid.class,
                result
        );

        assertNull(invalid.sourceOrderNumber());
        assertFalse(invalid.reason().isBlank());

        verifyNoInteractions(repository);
    }

    @Test
    void shouldPropagateDatabaseFailure() {
        var failure = new DataAccessResourceFailureException(
                "Database unavailable"
        );

        when(repository.applySnapshot(any(ProductionOrder.class)))
                .thenThrow(failure);

        var thrown = assertThrows(
                DataAccessResourceFailureException.class,
                () -> coordinator.ingest(manufacturingOrder(5))
        );

        assertSame(failure, thrown);

        verify(repository).applySnapshot(any(ProductionOrder.class));
    }

    private ManufacturingOrderDto manufacturingOrder(Integer quantity) {
        return new ManufacturingOrderDtoBuilder()
                .units(quantity)
                .build();
    }
}