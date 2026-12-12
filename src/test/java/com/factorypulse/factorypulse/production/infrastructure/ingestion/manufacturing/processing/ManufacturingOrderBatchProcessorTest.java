package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDecodingResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.Collections;
import java.util.List;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingOrderBatchProcessorTest {

    private ManufacturingOrderIngestionCoordinator coordinator;
    private ManufacturingOrderBatchProcessor processor;

    @BeforeEach
    void setUp() {
        coordinator = mock(ManufacturingOrderIngestionCoordinator.class);
        processor = new ManufacturingOrderBatchProcessor(coordinator);
    }

    @Test
    void shouldCountAllIngestionOutcomes() {
        var first = dto("PO-1001");
        var second = dto("PO-1002");
        var third = dto("PO-1003");
        var fourth = dto("PO-1004");
        var fifth = dto("PO-1005");

        when(coordinator.ingest(first))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1001"), APPLIED));

        when(coordinator.ingest(second))
                .thenReturn(new ManufacturingOrderIngestionResult.Invalid(
                        "PO-1002", "Invalid quantity"));

        when(coordinator.ingest(third))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1003"), DUPLICATE));

        when(coordinator.ingest(fourth))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1004"), STALE));

        when(coordinator.ingest(fifth))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1005"), CONFLICT));

        var result = processor.process(
                List.of(first, second, third, fourth, fifth)
        );

        assertEquals(
                new ManufacturingOrderBatchResult(1, 1, 1, 1, 1),
                result
        );

        assertEquals(5L, result.totalProcessed());

        var ordered = inOrder(coordinator);

        ordered.verify(coordinator).ingest(first);
        ordered.verify(coordinator).ingest(second);
        ordered.verify(coordinator).ingest(third);
        ordered.verify(coordinator).ingest(fourth);
        ordered.verify(coordinator).ingest(fifth);

        verifyNoMoreInteractions(coordinator);
    }

    @Test
    void shouldHandleEmptyBatch() {
        var result = processor.process(List.of());

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                result
        );

        verifyNoInteractions(coordinator);
    }

    @Test
    void shouldRejectNullBatch() {
        assertThrows(NullPointerException.class,
                () -> processor.process(null));

        verifyNoInteractions(coordinator);
    }

    @Test
    void shouldStopProcessingOnInfrastructureFailure() {
        var first = dto("PO-1001");
        var second = dto("PO-1002");
        var third = dto("PO-1003");
        var fourth = dto("PO-1004");
        var fifth = dto("PO-1005");

        var failure = new DataAccessResourceFailureException(
                "Database unavailable"
        );

        when(coordinator.ingest(first))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1001"), APPLIED));

        when(coordinator.ingest(second))
                .thenReturn(new ManufacturingOrderIngestionResult.Invalid(
                        "PO-1002", "Invalid quantity"));

        when(coordinator.ingest(third))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1003"), APPLIED));

        when(coordinator.ingest(fourth))
                .thenThrow(failure);

        var thrown = assertThrows(
                DataAccessResourceFailureException.class,
                () -> processor.process(
                        List.of(first, second, third, fourth, fifth))
        );

        assertSame(failure, thrown);

        var ordered = inOrder(coordinator);

        ordered.verify(coordinator).ingest(first);
        ordered.verify(coordinator).ingest(second);
        ordered.verify(coordinator).ingest(third);
        ordered.verify(coordinator).ingest(fourth);

        verify(coordinator, never()).ingest(fifth);

        verifyNoMoreInteractions(coordinator);
    }

    @Test
    void shouldProcessMixedDecodingAndIngestionOutcomes() {
        var first = dto("PO-1001");

        var invalidDomain = new ManufacturingOrderDtoBuilder()
                .orderNumber("PO-1003")
                .units(-5)
                .urgency("NORMAL")
                .state("PLANNED")
                .lastModified("2026-12-08T10:00:00Z")
                .build();

        var fourth = dto("PO-1004");

        when(coordinator.ingest(first))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1001"), APPLIED));

        when(coordinator.ingest(invalidDomain))
                .thenReturn(new ManufacturingOrderIngestionResult.Invalid(
                        "PO-1003", "Quantity must be positive"));

        when(coordinator.ingest(fourth))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1004"), DUPLICATE));

        var result = processor.processDecoded(List.of(
                new ManufacturingOrderDecodingResult.Decoded(first),
                new ManufacturingOrderDecodingResult.Invalid(
                        "PO-1002", "Incompatible quantity type"),
                new ManufacturingOrderDecodingResult.Decoded(invalidDomain),
                new ManufacturingOrderDecodingResult.Decoded(fourth)
        ));

        assertEquals(
                new ManufacturingOrderBatchResult(1, 0, 1, 0, 2),
                result
        );

        assertEquals(4L, result.totalProcessed());

        var ordered = inOrder(coordinator);

        ordered.verify(coordinator).ingest(first);
        ordered.verify(coordinator).ingest(invalidDomain);
        ordered.verify(coordinator).ingest(fourth);

        verifyNoMoreInteractions(coordinator);
    }

    @Test
    void shouldNotInvokeCoordinatorForDecodingFailure() {
        var result = processor.processDecoded(List.of(
                new ManufacturingOrderDecodingResult.Invalid(
                        "PO-1001", "Incompatible quantity type")
        ));

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 1),
                result
        );

        verifyNoInteractions(coordinator);
    }

    @Test
    void shouldStopDecodedBatchOnInfrastructureFailure() {
        var first = dto("PO-1001");
        var third = dto("PO-1003");
        var fourth = dto("PO-1004");

        var failure = new DataAccessResourceFailureException(
                "Database unavailable"
        );

        when(coordinator.ingest(first))
                .thenReturn(new ManufacturingOrderIngestionResult.Processed(
                        new ProductionOrderId("PO-1001"), APPLIED));

        when(coordinator.ingest(third))
                .thenThrow(failure);

        var thrown = assertThrows(
                DataAccessResourceFailureException.class,
                () -> processor.processDecoded(List.of(
                        new ManufacturingOrderDecodingResult.Decoded(first),
                        new ManufacturingOrderDecodingResult.Invalid(
                                "PO-1002", "Incompatible quantity type"),
                        new ManufacturingOrderDecodingResult.Decoded(third),
                        new ManufacturingOrderDecodingResult.Decoded(fourth)
                ))
        );

        assertSame(failure, thrown);

        var ordered = inOrder(coordinator);

        ordered.verify(coordinator).ingest(first);
        ordered.verify(coordinator).ingest(third);

        verify(coordinator, never()).ingest(fourth);

        verifyNoMoreInteractions(coordinator);
    }

    @Test
    void shouldHandleEmptyDecodedBatch() {
        var result = processor.processDecoded(List.of());

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                result
        );

        verifyNoInteractions(coordinator);
    }

    @Test
    void shouldRejectNullDecodedBatch() {
        assertThrows(
                NullPointerException.class,
                () -> processor.processDecoded(null)
        );

        verifyNoInteractions(coordinator);
    }

    @Test
    void shouldTreatNullDecodingResultAsInvalid() {
        var result = processor.processDecoded(
                Collections.singletonList(null)
        );

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 1),
                result
        );

        verifyNoInteractions(coordinator);
    }

    private ManufacturingOrderDto dto(String orderNumber) {
        return new ManufacturingOrderDtoBuilder()
                .orderNumber(orderNumber)
                .units(10)
                .urgency("NORMAL")
                .state("PLANNED")
                .lastModified("2026-12-08T10:00:00Z")
                .build();
    }
}