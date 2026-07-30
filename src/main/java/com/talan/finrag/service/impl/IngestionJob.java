package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.util.ByteArrayMultipartFile;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * Execute le pipeline d'ingestion en arriere-plan.
 * Le frontend s'abonne a /topic/ingestion/{id} (WebSocket/STOMP) pour suivre currentStep.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionJob {

    private final IDocumentService documentService;
    private final IChunkStorageService chunkStorageService;
    private final IngestionProgressService progressService;

    @Async
    public void run(
            UUID ingestionId,
            byte[] fileData,
            String filename,
            String contentType,
            DocumentType documentType,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID conversationId,
            long startMs
    ) {
        MultipartFile file = new ByteArrayMultipartFile(filename, fileData);

        try {
            DocumentUploadResponseDto result = documentType == DocumentType.REPORT
                    ? documentService.ingestReport(file, strategy, chunkSize, overlap, ingestionId, conversationId)
                    : documentService.ingestRegulation(file, strategy, chunkSize, overlap, ingestionId, conversationId);

            progressService.setStep(ingestionId, "saving");
            progressService.markIndexed(ingestionId, fileData, contentType, result.totalChunks(), startMs);

            log.info("[INGESTION] Succes | id={} | duree={} ms | chunks={} | conversationId={}",
                    ingestionId, System.currentTimeMillis() - startMs, result.totalChunks(), conversationId);
        } catch (Exception e) {
            log.warn("[INGESTION] Echec | id={} | erreur={}", ingestionId, e.getMessage());
            cleanupChunks(ingestionId, documentType);
            progressService.markFailed(ingestionId, e.getMessage());
        }
    }

    private void cleanupChunks(UUID ingestionId, DocumentType documentType) {
        try {
            chunkStorageService.deleteByIngestionId(ingestionId, documentType);
        } catch (Exception ex) {
            log.warn("Impossible de supprimer les chunks pour {} : {}", ingestionId, ex.getMessage());
        }
    }
}
