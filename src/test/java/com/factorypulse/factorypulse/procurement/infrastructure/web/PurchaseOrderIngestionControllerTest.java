package com.factorypulse.factorypulse.procurement.infrastructure.web;

import com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.PurchaseOrderBatchResult;
import com.factorypulse.factorypulse.procurement.infrastructure.ingestion.csv.PurchaseOrderCsvIngestion;
import com.factorypulse.factorypulse.shared.infrastructure.ingestion.csv.CsvDecodingException;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PurchaseOrderIngestionControllerTest {

    private final PurchaseOrderCsvIngestion ingestion =
            mock(PurchaseOrderCsvIngestion.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                    new PurchaseOrderIngestionController(ingestion)
            )
            .build();

    @Test
    void shouldImportPurchaseOrders() throws Exception {
        String payload = "purchase-order-csv";

        when(ingestion.ingest(payload))
                .thenReturn(
                        new PurchaseOrderBatchResult(3, 0, 0, 0, 0)
                );

        mockMvc.perform(
                        post("/api/procurement/import")
                                .contentType("text/csv")
                                .content(payload)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applied").value(3))
                .andExpect(jsonPath("$.invalid").value(0));

        verify(ingestion).ingest(payload);
    }

    @Test
    void shouldRejectMalformedCsv() throws Exception {
        String payload = "invalid-csv";

        when(ingestion.ingest(payload))
                .thenThrow(new CsvDecodingException(
                        "Unexpected purchase order CSV headers"
                ));

        mockMvc.perform(
                        post("/api/procurement/import")
                                .contentType("text/csv")
                                .content(payload)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(
                        "Unexpected purchase order CSV headers"
                ));
    }

    @Test
    void shouldRejectUnsupportedContentType()
            throws Exception {

        mockMvc.perform(
                        post("/api/procurement/import")
                                .contentType("application/json")
                                .content("{}")
                )
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(ingestion);
    }
}