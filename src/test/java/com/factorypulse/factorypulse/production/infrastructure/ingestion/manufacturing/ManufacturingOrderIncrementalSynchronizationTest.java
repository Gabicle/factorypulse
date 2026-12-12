package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChange;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePage;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderChangePageDecoder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.decoding.ManufacturingOrderDecodingResult;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.fixtures.ManufacturingOrderDtoBuilder;
import com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing.processing.ManufacturingOrderChangePageProcessor;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpoint;
import com.factorypulse.factorypulse.shared.ingestion.IngestionCheckpointRepository;
import com.factorypulse.factorypulse.shared.ingestion.IngestionFeedKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManufacturingOrderIncrementalSynchronizationTest {

    private static final String SOURCE_KEY = "manufacturer-a";
    private static final IngestionFeedKey FEED_KEY =
            new IngestionFeedKey(SOURCE_KEY);

    private static final int PAGE_SIZE = 50;
    private static final long CHECKPOINT = 100L;
    private static final String PAYLOAD = "raw-json-payload";

    private final ManufacturingOrderHttpClient httpClient =
            mock(ManufacturingOrderHttpClient.class);

    private final ManufacturingOrderChangePageDecoder decoder =
            mock(ManufacturingOrderChangePageDecoder.class);

    private final ManufacturingOrderChangePageProcessor processor =
            mock(ManufacturingOrderChangePageProcessor.class);

    private final IngestionCheckpointRepository checkpointRepository =
            mock(IngestionCheckpointRepository.class);

    private final ManufacturingOrderIncrementalSynchronization synchronization =
            new ManufacturingOrderIncrementalSynchronization(
                    httpClient,
                    decoder,
                    processor,
                    checkpointRepository,
                    SOURCE_KEY,
                    PAGE_SIZE
            );

    @BeforeEach
    void setUp() {
        when(checkpointRepository.loadOrInitialize(FEED_KEY))
                .thenReturn(new IngestionCheckpoint(
                        FEED_KEY,
                        CHECKPOINT,
                        Instant.parse("2026-12-10T10:00:00Z")
                ));
    }

    @Test
    void shouldAdvanceCheckpointAfterProcessingPage() {
        var page = page();

        var batchResult =
                new ManufacturingOrderBatchResult(2, 0, 0, 0, 0);

        stubPage(page);

        when(processor.process(FEED_KEY, page))
                .thenReturn(batchResult);

        when(checkpointRepository.advance(FEED_KEY, CHECKPOINT, 102L))
                .thenReturn(true);

        assertEquals(batchResult, synchronization.synchronize());

        var ordered = inOrder(
                checkpointRepository,
                httpClient,
                decoder,
                processor
        );

        ordered.verify(checkpointRepository)
                .loadOrInitialize(FEED_KEY);

        ordered.verify(httpClient)
                .fetchChanges(CHECKPOINT, PAGE_SIZE);

        ordered.verify(decoder)
                .decode(PAYLOAD, CHECKPOINT, PAGE_SIZE);

        ordered.verify(processor)
                .process(FEED_KEY, page);

        ordered.verify(checkpointRepository)
                .advance(FEED_KEY, CHECKPOINT, 102L);
    }

    @Test
    void shouldAdvanceCheckpointAfterHandlingRejectedRecords() {
        var page = page();

        var batchResult =
                new ManufacturingOrderBatchResult(0, 0, 0, 1, 1);

        stubPage(page);

        when(processor.process(FEED_KEY, page))
                .thenReturn(batchResult);

        when(checkpointRepository.advance(FEED_KEY, CHECKPOINT, 102L))
                .thenReturn(true);

        assertEquals(batchResult, synchronization.synchronize());

        verify(checkpointRepository)
                .advance(FEED_KEY, CHECKPOINT, 102L);
    }

    @Test
    void shouldNotAdvanceCheckpointForEmptyPage() {
        stubPage(new ManufacturingOrderChangePage(
                CHECKPOINT,
                List.of()
        ));

        var result = synchronization.synchronize();

        assertEquals(
                new ManufacturingOrderBatchResult(0, 0, 0, 0, 0),
                result
        );

        verifyNoInteractions(processor);

        verifyCheckpointNotAdvanced();
    }

    @Test
    void shouldNotAdvanceCheckpointWhenHttpRequestFails() {
        var failure = new IllegalStateException("Manufacturer unavailable");

        when(httpClient.fetchChanges(CHECKPOINT, PAGE_SIZE))
                .thenThrow(failure);

        var exception = assertThrows(
                IllegalStateException.class,
                synchronization::synchronize
        );

        assertSame(failure, exception);

        verifyNoInteractions(decoder, processor);

        verifyCheckpointNotAdvanced();
    }

    @Test
    void shouldNotAdvanceCheckpointWhenDecodingFails() {
        when(httpClient.fetchChanges(CHECKPOINT, PAGE_SIZE))
                .thenReturn(PAYLOAD);

        var failure = new IllegalArgumentException("Invalid sequence ordering");

        when(decoder.decode(PAYLOAD, CHECKPOINT, PAGE_SIZE))
                .thenThrow(failure);

        var exception = assertThrows(
                IllegalArgumentException.class,
                synchronization::synchronize
        );

        assertSame(failure, exception);

        verifyNoInteractions(processor);

        verifyCheckpointNotAdvanced();
    }

    @Test
    void shouldNotAdvanceCheckpointWhenProcessingFails() {
        var page = page();

        stubPage(page);

        var failure = new IllegalStateException("Database unavailable");

        when(processor.process(FEED_KEY, page))
                .thenThrow(failure);

        var exception = assertThrows(
                IllegalStateException.class,
                synchronization::synchronize
        );

        assertSame(failure, exception);

        verifyCheckpointNotAdvanced();
    }

    @Test
    void shouldFailWhenCheckpointWasConcurrentlyModified() {
        var page = page();

        stubPage(page);

        when(processor.process(FEED_KEY, page))
                .thenReturn(
                        new ManufacturingOrderBatchResult(2, 0, 0, 0, 0)
                );

        when(checkpointRepository.advance(FEED_KEY, CHECKPOINT, 102L))
                .thenReturn(false);

        var exception = assertThrows(
                IllegalStateException.class,
                synchronization::synchronize
        );

        assertTrue(
                exception.getMessage().contains("Checkpoint changed")
        );

        verify(checkpointRepository, times(1))
                .advance(FEED_KEY, CHECKPOINT, 102L);
    }

    @Test
    void shouldPropagateCheckpointPersistenceFailure() {
        var page = page();

        stubPage(page);

        when(processor.process(FEED_KEY, page))
                .thenReturn(
                        new ManufacturingOrderBatchResult(2, 0, 0, 0, 0)
                );

        var failure = new IllegalStateException(
                "Checkpoint persistence failed"
        );

        when(checkpointRepository.advance(FEED_KEY, CHECKPOINT, 102L))
                .thenThrow(failure);

        var exception = assertThrows(
                IllegalStateException.class,
                synchronization::synchronize
        );

        assertSame(failure, exception);
    }

    private void stubPage(ManufacturingOrderChangePage page) {
        when(httpClient.fetchChanges(CHECKPOINT, PAGE_SIZE))
                .thenReturn(PAYLOAD);

        when(decoder.decode(PAYLOAD, CHECKPOINT, PAGE_SIZE))
                .thenReturn(page);
    }

    private void verifyCheckpointNotAdvanced() {
        verify(checkpointRepository, never())
                .advance(any(IngestionFeedKey.class), anyLong(), anyLong());
    }

    private ManufacturingOrderChangePage page() {
        return new ManufacturingOrderChangePage(
                102L,
                List.of(
                        change(101L, "PO-1042"),
                        change(102L, "PO-1043")
                )
        );
    }

    private ManufacturingOrderChange change(
            long sequence,
            String orderNumber
    ) {
        var order = new ManufacturingOrderDtoBuilder()
                .orderNumber(orderNumber)
                .units(10)
                .urgency("normal")
                .lastModified("2026-12-10T10:00:00Z")
                .build();

        return new ManufacturingOrderChange(
                sequence,
                new ManufacturingOrderDecodingResult.Decoded(order)
        );
    }
}