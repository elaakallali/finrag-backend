package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionJobStatusDto;
import com.talan.finrag.enums.IngestionStep;
import com.talan.finrag.websocket.IngestionWebSocketHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class IngestionJobRegistryTest {

    @Mock
    private IngestionWebSocketHandler ingestionWebSocketHandler;

    private IngestionJobRegistry registry;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        registry = new IngestionJobRegistry(ingestionWebSocketHandler);
    }

    @Test
    void create_pushesQueuedStatusOverWebSocket() {
        String jobId = registry.create("mon-fichier.pdf");

        ArgumentCaptor<IngestionJobStatusDto> statusCaptor = ArgumentCaptor.forClass(IngestionJobStatusDto.class);
        verify(ingestionWebSocketHandler).send(eq(jobId), statusCaptor.capture());
        assertThat(statusCaptor.getValue().step()).isEqualTo(IngestionStep.QUEUED);
        assertThat(statusCaptor.getValue().failed()).isFalse();
    }

    @Test
    void updateStep_pushesNewStepOverWebSocket() {
        String jobId = registry.create("mon-fichier.pdf");

        registry.updateStep(jobId, IngestionStep.PARSING);

        ArgumentCaptor<IngestionJobStatusDto> statusCaptor = ArgumentCaptor.forClass(IngestionJobStatusDto.class);
        verify(ingestionWebSocketHandler, times(2)).send(eq(jobId), statusCaptor.capture());
        assertThat(statusCaptor.getValue().step()).isEqualTo(IngestionStep.PARSING);
        assertThat(registry.get(jobId)).get().extracting(IngestionJobStatusDto::step).isEqualTo(IngestionStep.PARSING);
    }

    @Test
    void fail_pushesFailedStatusButKeepsCurrentStep() {
        String jobId = registry.create("mon-fichier.pdf");
        registry.updateStep(jobId, IngestionStep.CHUNKING);

        registry.fail(jobId, "boom");

        ArgumentCaptor<IngestionJobStatusDto> statusCaptor = ArgumentCaptor.forClass(IngestionJobStatusDto.class);
        verify(ingestionWebSocketHandler, times(3)).send(eq(jobId), statusCaptor.capture());
        IngestionJobStatusDto lastStatus = statusCaptor.getValue();
        assertThat(lastStatus.failed()).isTrue();
        assertThat(lastStatus.errorMessage()).isEqualTo("boom");
        assertThat(lastStatus.step()).isEqualTo(IngestionStep.CHUNKING);
    }

    @Test
    void complete_pushesDoneStatusWithHistoryId() {
        String jobId = registry.create("mon-fichier.pdf");

        registry.complete(jobId, 42L);

        ArgumentCaptor<IngestionJobStatusDto> statusCaptor = ArgumentCaptor.forClass(IngestionJobStatusDto.class);
        verify(ingestionWebSocketHandler, times(2)).send(eq(jobId), statusCaptor.capture());
        assertThat(statusCaptor.getValue().step()).isEqualTo(IngestionStep.DONE);
        assertThat(statusCaptor.getValue().historyId()).isEqualTo(42L);
    }

    @Test
    void updateStep_withUnknownJobId_doesNotPushAnything() {
        registry.updateStep("id-inconnu", IngestionStep.PARSING);

        verify(ingestionWebSocketHandler, times(0)).send(any(), any());
    }
}
