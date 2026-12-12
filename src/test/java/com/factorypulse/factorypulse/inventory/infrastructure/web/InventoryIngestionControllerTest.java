package com.factorypulse.factorypulse.inventory.infrastructure.web;

import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.InventoryBatchResult;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.InventoryCsvIngestion;
import com.factorypulse.factorypulse.inventory.infrastructure.ingestion.csv.decoding.InventoryCsvDecodingException;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InventoryIngestionControllerTest {

    private final InventoryCsvIngestion ingestion =
            mock(InventoryCsvIngestion.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                    new InventoryIngestionController(ingestion)
            )
            .build();

    @Test
    void shouldImportInventoryCsv() throws Exception {
        String payload = "sample-csv";

        when(ingestion.ingest(payload))
                .thenReturn(
                        new InventoryBatchResult(3, 0, 0, 0, 0)
                );

        mockMvc.perform(
                        post("/api/inventory/import")
                                .contentType("text/csv")
                                .content(payload)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applied").value(3))
                .andExpect(jsonPath("$.invalid").value(0));

        verify(ingestion).ingest(payload);
    }

    @Test
    void shouldReturnBadRequestForMalformedCsv()
            throws Exception {

        String payload = "invalid-csv";

        when(ingestion.ingest(payload))
                .thenThrow(new InventoryCsvDecodingException(
                        "Unexpected inventory CSV headers"
                ));

        mockMvc.perform(
                        post("/api/inventory/import")
                                .contentType("text/csv")
                                .content(payload)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(
                        "Unexpected inventory CSV headers"
                ));
    }

    @Test
    void shouldRejectUnsupportedContentType()
            throws Exception {

        mockMvc.perform(
                        post("/api/inventory/import")
                                .contentType("application/json")
                                .content("{}")
                )
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(ingestion);
    }
}