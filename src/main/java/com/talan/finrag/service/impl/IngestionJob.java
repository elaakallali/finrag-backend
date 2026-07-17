package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStatus;
import com.talan.finrag.repository.DocumentIngestionRepository;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.util.ByteArrayMultipartFile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Execute le pipeline d'ingestion en arriere-plan.
 * Le frontend poll GET /api/documents/{id}/status pour suivre currentStep.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionJob {

    private final DocumentIngestionRepository ingestionRepository;
    private final IDocumentService documentService;
    private final IChunkStorageService chunkStorageService;
    private final IngestionProgressService progressService;

    @Async
    @Transactional
    public void run(
            UUID ingestionId,
            byte[] fileData,
            String filename,
            String contentType,
            DocumentType documentType,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            long startMs
    ) {
        MultipartFile file = new ByteArrayMultipartFile(filename, fileData);

        try {
            DocumentUploadResponseDto result = documentType == DocumentType.REPORT
                    ? documentService.ingestReport(file, strategy, chunkSize, overlap, ingestionId)
                    : documentService.ingestRegulation(file, strategy, chunkSize, overlap, ingestionId);

            progressService.setStep(ingestionId, "saving");

            DocumentIngestion ingestion = ingestionRepository.findById(ingestionId)
                    .orElseThrow(() -> new IllegalStateException("Ingestion introuvable : " + ingestionId));

            long durationMs = System.currentTimeMillis() - startMs;
            ingestion.setFileData(fileData);
            ingestion.setContentType(contentType);
            ingestion.setFileSize((long) fileData.length);
            ingestion.setStatus(IngestionStatus.INDEXED);
            ingestion.setChunkCount(result.totalChunks());
            ingestion.setDurationMs(durationMs);
            ingestion.setCurrentStep("saving");
            ingestionRepository.save(ingestion);

            log.info("[INGESTION] Succes | id={} | duree={} ms | chunks={}",
                    ingestionId, durationMs, result.totalChunks());
        } catch (Exception e) {
            log.warn("[INGESTION] Echec | id={} | erreur={}", ingestionId, e.getMessage());
            markFailed(ingestionId, documentType, e.getMessage());
        }
    }

    private void markFailed(UUID ingestionId, DocumentType documentType, String error) {
        try {
            chunkStorageService.deleteByIngestionId(ingestionId, documentType);
        } catch (Exception ex) {
            log.warn("Impossible de supprimer les chunks pour {} : {}", ingestionId, ex.getMessage());
        }

        ingestionRepository.findById(ingestionId).ifPresent(ingestion -> {
            ingestion.setStatus(IngestionStatus.FAILED);
            ingestion.setErrorMessage(error != null ? error : "Ingestion failed");
            ingestionRepository.save(ingestion);
        });
    }
}
