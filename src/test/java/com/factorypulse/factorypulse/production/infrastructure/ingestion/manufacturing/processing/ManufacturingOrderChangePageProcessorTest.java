package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing;

import com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome;
import com.factorypulse.factorypulse.production.domain.ProductionOrderId;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.ManufacturingOrderBatchResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChange;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePage;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDecodingResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDto;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejection;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionCategory;
import com.factorypulse.factorypulse.shared.ingestion.IngestionRejectionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static com.factorypulse.factorypulse.production.application.port.ProductionOrderWriteOutcome.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingOrderChangePageProcessorTest {

    private static final IngestionFeedKey FEED_KEY =
            new IngestionFeedKey("manufacturer-a");

    private final ManufacturingOrderIngestionCoordinator coordinator =
            mock(ManufacturingOrderIngestionCoordinator.class);

    private final IngestionRejectionRepository rejectionRepository =
            mock(IngestionRejectionRepository.class);

    private final ManufacturingOrderChangePageProcessor processor =
            new ManufacturingOrderChangePageProcessor(
                    coordinator,
                    rejectionRepository
            );

    @Test
    void shouldHandleEmptyPage() {
        var result = processor.process(
                FEED_KEY,
                new ManufacturingOrderChangePage(100L, List.of())
        );

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                result
        );

        verifyNoInteractions(coordinator, rejectionRepository);
    }

    @ParameterizedTest
    @EnumSource(
            value = ProductionOrderWriteOutcome.class,
            names = {"APPLIED", "STALE", "DUPLICATE"}
    )
    void shouldHandleSuccessfulOutcome(
            ProductionOrderWriteOutcome outcome
    ) {
        var order = order("PO-1042");

        stubOutcome(order, outcome);

        var result = processor.process(
                FEED_KEY,
                page(change(101L, order))
        );

        var expected = new ManufacturingOrderBatchResult(
                outcome == APPLIED ? 1 : 0,
                outcome == STALE ? 1 : 0,
                outcome == DUPLICATE ? 1 : 0,
                0,
                0
        );

        assertEquals(expected, result);
        verify(coordinator).ingest(order);
        verifyNoInteractions(rejectionRepository);
    }

    @Test
    void shouldPersistConflictingOrder() {
        var order = order("PO-1042");

        stubOutcome(order, CONFLICT);

        var result = processor.process(
                FEED_KEY,
                page(change(101L, order))
        );

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 1, 0),
                result
        );

        verify(rejectionRepository).record(
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        "PO-1042",
                        IngestionRejectionCategory.CONFLICT,
                        "Same source version with different content"
                )
        );
    }

    @Test
    void shouldPersistInvalidDomainData() {
        var order = order("PO-1042");

        when(coordinator.ingest(order))
                .thenReturn(
                        new ManufacturingOrderIngestionResult.Invalid(
                                "PO-1042",
                                "Quantity must be positive"
                        )
                );

        var result = processor.process(
                FEED_KEY,
                page(change(101L, order))
        );

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 1),
                result
        );

        verify(rejectionRepository).record(
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        "PO-1042",
                        IngestionRejectionCategory.INVALID,
                        "Quantity must be positive"
                )
        );
    }

    @Test
    void shouldPersistDecodingFailureWithoutCallingCoordinator() {
        var change = invalidChange(101L);

        var result = processor.process(
                FEED_KEY,
                page(change)
        );

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 1),
                result
        );

        verifyNoInteractions(coordinator);

        verify(rejectionRepository).record(
                new IngestionRejection(
                        FEED_KEY,
                        101L,
                        null,
                        IngestionRejectionCategory.INVALID,
                        "JSON decoding failed: Invalid JSON structure"
                )
        );
    }

    @Test
    void shouldProcessMixedOutcomes() {
        var applied = order("PO-1042");
        var stale = order("PO-1043");
        var duplicate = order("PO-1044");
        var conflict = order("PO-1045");

        stubOutcome(applied, APPLIED);
        stubOutcome(stale, STALE);
        stubOutcome(duplicate, DUPLICATE);
        stubOutcome(conflict, CONFLICT);

        var result = processor.process(
                FEED_KEY,
                page(
                        change(101L, applied),
                        change(102L, stale),
                        change(103L, duplicate),
                        change(104L, conflict),
                        invalidChange(105L)
                )
        );

        assertEquals(
                new ManufacturingOrderBatchResult(1, 1, 1, 1, 1),
                result
        );

        assertEquals(5L, result.totalProcessed());

        verify(rejectionRepository, times(2))
                .record(any(IngestionRejection.class));
    }

    @Test
    void shouldStopWhenCoordinatorFails() {
        var first = order("PO-1042");
        var second = order("PO-1043");
        var third = order("PO-1044");

        stubOutcome(first, APPLIED);

        var failure = new IllegalStateException("Database unavailable");

        when(coordinator.ingest(second)).thenThrow(failure);

        var exception = assertThrows(
                IllegalStateException.class,
                () -> processor.process(
                        FEED_KEY,
                        page(
                                change(101L, first),
                                change(102L, second),
                                change(103L, third)
                        )
                )
        );

        assertSame(failure, exception);

        verify(coordinator).ingest(first);
        verify(coordinator).ingest(second);
        verify(coordinator, never()).ingest(third);

        verifyNoInteractions(rejectionRepository);
    }

    @Test
    void shouldStopWhenRejectionPersistenceFails() {
        var first = order("PO-1042");
        var third = order("PO-1044");

        stubOutcome(first, APPLIED);

        var failure = new IllegalStateException(
                "Cannot persist rejection"
        );

        doThrow(failure)
                .when(rejectionRepository)
                .record(any(IngestionRejection.class));

        var exception = assertThrows(
                IllegalStateException.class,
                () -> processor.process(
                        FEED_KEY,
                        page(
                                change(101L, first),
                                invalidChange(102L),
                                change(103L, third)
                        )
                )
        );

        assertSame(failure, exception);

        verify(coordinator).ingest(first);
        verify(rejectionRepository).record(any(IngestionRejection.class));
        verify(coordinator, never()).ingest(third);
    }

    private void stubOutcome(
            ManufacturingOrderDto order,
            ProductionOrderWriteOutcome outcome
    ) {
        when(coordinator.ingest(order))
                .thenReturn(
                        new ManufacturingOrderIngestionResult.Processed(
                                new ProductionOrderId(order.orderNumber()),
                                outcome
                        )
                );
    }

    private ManufacturingOrderChangePage page(
            ManufacturingOrderChange... changes
    ) {
        return new ManufacturingOrderChangePage(
                changes[changes.length - 1].sequence(),
                List.of(changes)
        );
    }

    private ManufacturingOrderChange change(
            long sequence,
            ManufacturingOrderDto order
    ) {
        return new ManufacturingOrderChange(
                sequence,
                new ManufacturingOrderDecodingResult.Decoded(order)
        );
    }

    private ManufacturingOrderChange invalidChange(long sequence) {
        return new ManufacturingOrderChange(
                sequence,
                new ManufacturingOrderDecodingResult.Invalid(
                        null,
                        "Invalid JSON structure"
                )
        );
    }

    private ManufacturingOrderDto order(String orderNumber) {
        return new ManufacturingOrderDtoBuilder()
                .orderNumber(orderNumber)
                .units(10)
                .urgency("normal")
                .lastModified("2026-12-10T10:00:00Z")
                .build();
    }
}