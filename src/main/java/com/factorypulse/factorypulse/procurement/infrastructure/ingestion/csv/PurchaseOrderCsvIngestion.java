package com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv;

import com.factorypulse.factorypulse.procurement.application.port.PurchaseOrderRepository;
import com.factorypulse.factorypulse.procurement.domain.PurchaseOrder;
import com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.processing.PurchaseOrderCsvMapper;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDocumentDecoder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Service
public final class PurchaseOrderCsvIngestion {

    private static final Logger log =
            LoggerFactory.getLogger(PurchaseOrderCsvIngestion.class);

    private static final List<String> EXPECTED_HEADERS = List.of(
            "purchase_order_id",
            "supplier_id",
            "component_id",
            "ordered_quantity",
            "received_quantity",
            "expected_delivery_date",
            "status",
            "source_version",
            "source_updated_at"
    );

    private final PurchaseOrderCsvMapper mapper;
    private final PurchaseOrderRepository repository;

    public PurchaseOrderCsvIngestion(
            PurchaseOrderCsvMapper mapper,
            PurchaseOrderRepository repository
    ) {
        this.mapper = Objects.requireNonNull(mapper);
        this.repository = Objects.requireNonNull(repository);
    }

    public PurchaseOrderBatchResult ingest(String payload) {
        var rows = CsvDocumentDecoder.decode(
                payload,
                EXPECTED_HEADERS,
                "purchase order"
        );

        int applied = 0;
        int stale = 0;
        int duplicate = 0;
        int conflict = 0;
        int invalid = 0;

        for (var row : rows) {
            PurchaseOrder order;

            try {
                order = mapper.map(row);

            } catch (IllegalArgumentException exception) {
                invalid++;

                log.warn(
                        "Invalid purchase order record {}: {}",
                        row.recordNumber(),
                        exception.getMessage()
                );

                continue;
            }

            switch (repository.applySnapshot(order)) {
                case APPLIED -> applied++;
                case STALE -> stale++;
                case DUPLICATE -> duplicate++;

                case CONFLICT -> {
                    conflict++;

                    log.warn(
                            "Conflicting purchase order: {}",
                            order.id()
                    );
                }
            }
        }

        return new PurchaseOrderBatchResult(
                applied,
                stale,
                duplicate,
                conflict,
                invalid
        );
    }
}