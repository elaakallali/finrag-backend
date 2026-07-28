package com.talan.finrag.service.impl;

import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.enums.IngestionStatus;
import com.talan.finrag.repository.DocumentIngestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Met a jour l'etat d'une ingestion et notifie les abonnes WebSocket.
 * REQUIRES_NEW sur setStep : chaque etape est committee tout de suite (snapshot WS fiable).
 */
@Service
@RequiredArgsConstructor
public class IngestionProgressService {

    private final DocumentIngestionRepository ingestionRepository;
    private final IngestionWsNotifier ingestionWsNotifier;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void setStep(UUID ingestionId, String step) {
        if (ingestionId == null) {
            return;
        }
        ingestionRepository.findById(ingestionId).ifPresent(ingestion -> {
            ingestion.setCurrentStep(step);
            DocumentIngestion saved = ingestionRepository.save(ingestion);
            ingestionWsNotifier.publish(saved);
        });
    }

    @Transactional
    public void markIndexed(
            UUID ingestionId,
            byte[] fileData,
            String contentType,
            int totalChunks,
            long startMs
    ) {
        DocumentIngestion ingestion = ingestionRepository.findById(ingestionId)
                .orElseThrow(() -> new IllegalStateException("Ingestion introuvable : " + ingestionId));

        long durationMs = System.currentTimeMillis() - startMs;
        ingestion.setFileData(fileData);
        ingestion.setContentType(contentType);
        ingestion.setFileSize((long) fileData.length);
        ingestion.setStatus(IngestionStatus.INDEXED);
        ingestion.setChunkCount(totalChunks);
        ingestion.setDurationMs(durationMs);
        ingestion.setCurrentStep("saving");
        DocumentIngestion saved = ingestionRepository.save(ingestion);
        ingestionWsNotifier.publish(saved);
    }

    @Transactional
    public void markFailed(UUID ingestionId, String error) {
        ingestionRepository.findById(ingestionId).ifPresent(ingestion -> {
            ingestion.setStatus(IngestionStatus.FAILED);
            ingestion.setErrorMessage(error != null ? error : "Ingestion failed");
            DocumentIngestion saved = ingestionRepository.save(ingestion);
            ingestionWsNotifier.publish(saved);
        });
    }
}
