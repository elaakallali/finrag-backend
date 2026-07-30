package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentPageDto;
import com.talan.finrag.dto.IngestionProgressDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.IngestionStepDto;
import com.talan.finrag.enums.DocumentType;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface IDocumentHistoryService {

    DocumentPageDto listDocuments(String name, int page);

    /** Étapes du pipeline d'ingestion affichées côté frontend. */
    List<IngestionStepDto> getIngestionSteps();

    /** Statut courant d'une ingestion (utilise pour le snapshot WebSocket a l'abonnement). */
    IngestionProgressDto getIngestionStatus(UUID id);

    /**
     * Demarre l'ingestion en arriere-plan et renvoie l'id tout de suite.
     * Le frontend s'abonne ensuite a /topic/ingestion/{id}.
     *
     * @param conversationId discussion liee (rapports user), null pour reglementations admin
     */
    IngestionResponseDto ingest(
            MultipartFile file,
            DocumentType documentType,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID conversationId
    );

    Resource getDocumentFile(UUID id);

    byte[] getDocumentBytes(UUID id);

    String getDocumentFilename(UUID id);

    String getDocumentContentType(UUID id);

    void deleteDocument(UUID id);
}
