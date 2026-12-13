package com.factorypulse.factorypulse.quality.infrastructure.web;

import com.factorypulse.factorypulse.quality.infrastructure.ingestion.QualityInspectionBatchResult;
import com.factorypulse.factorypulse.quality.infrastructure.ingestion.QualityInspectionIngestion;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class QualityInspectionIngestionControllerTest {

    private final QualityInspectionIngestion ingestion =
            mock(QualityInspectionIngestion.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                    new QualityInspectionIngestionController(ingestion)
            )
            .build();

    @Test
    void shouldSynchronizeQualityInspections() throws Exception {

        when(ingestion.synchronize())
                .thenReturn(
                        new QualityInspectionBatchResult(3, 0, 0, 0, 0)
                );

        mockMvc.perform(post("/api/quality/synchronize"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applied").value(3))
                .andExpect(jsonPath("$.stale").value(0))
                .andExpect(jsonPath("$.duplicate").value(0))
                .andExpect(jsonPath("$.conflict").value(0))
                .andExpect(jsonPath("$.invalid").value(0));

        verify(ingestion).synchronize();
    }
}