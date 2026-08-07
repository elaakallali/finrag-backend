package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentPageDto;
import com.talan.finrag.dto.DocumentSummaryDto;
import com.talan.finrag.dto.IngestionProgressDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.IngestionStepDto;
import com.talan.finrag.entity.Conversation;
import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStatus;
import com.talan.finrag.repository.ConversationRepository;
import com.talan.finrag.repository.DocumentIngestionRepository;
import com.talan.finrag.repository.specification.DocumentIngestionSpecification;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentHistoryService implements IDocumentHistoryService {

    private static final int PAGE_SIZE = 5;

    private final DocumentIngestionRepository ingestionRepository;
    private final ConversationRepository conversationRepository;
    private final IChunkStorageService chunkStorageService;
    private final IngestionJob ingestionJob;
    private final IngestionWsNotifier ingestionWsNotifier;

    @Override
    public List<IngestionStepDto> getIngestionSteps() {
        return List.of(
                new IngestionStepDto("upload", "Envoi du fichier au serveur"),
                new IngestionStepDto("parsing", "Parsing du PDF en cours"),
                new IngestionStepDto("chunking", "Chunking en cours"),
                new IngestionStepDto("storage", "Embedding et stockage dans le vector store"),
                new IngestionStepDto("saving", "Enregistrement du PDF en base")
        );
    }

    @Override
    @Transactional(readOnly = true)
    public IngestionProgressDto getIngestionStatus(UUID id) {
        DocumentIngestion ingestion = ingestionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ingestion introuvable : " + id));

        return new IngestionProgressDto(
                ingestion.getId(),
                ingestion.getStatus(),
                ingestion.getCurrentStep(),
                ingestion.getErrorMessage()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentPageDto listDocuments(String name, int page) {
        Specification<DocumentIngestion> spec = DocumentIngestionSpecification.filenameContains(name)
                .and(DocumentIngestionSpecification.documentTypeIs(DocumentType.REGULATION));
        Pageable pageable = PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "uploadedAt"));
        Page<DocumentIngestion> result = ingestionRepository.findAll(spec, pageable);

        List<DocumentSummaryDto> content = result.getContent().stream()
                .map(this::toSummary)
                .toList();

        return new DocumentPageDto(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Override
    public IngestionResponseDto ingest(
            MultipartFile file,
            DocumentType documentType,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID conversationId
    ) {
        long start = System.currentTimeMillis();
        validatePdf(file);

        String filename = resolveFilename(file);
        byte[] fileData;
        try {
            fileData = file.getBytes();
        } catch (Exception e) {
            throw new IllegalArgumentException("Impossible de lire le fichier PDF", e);
        }

        // saveAndFlush : commit immediat pour que le job async (et le WebSocket) voient la ligne
        Conversation conversation = resolveConversation(conversationId);

        DocumentIngestion ingestion = ingestionRepository.saveAndFlush(
                DocumentIngestion.builder()
                        .filename(filename)
                        .documentType(documentType)
                        .chunkingStrategy(strategy)
                        .chunkSize(chunkSize)
                        .overlap(overlap)
                        .status(IngestionStatus.PROCESSING)
                        .currentStep("upload")
                        .uploadedAt(Instant.now())
                        .conversation(conversation) // FK JPA (nullable pour les regulations admin)
                        .build()
        );

        log.info("[INGESTION] Demarree en async | id={} | fichier={} | conversationId={}",
                ingestion.getId(), filename, conversationId);
        ingestionWsNotifier.publish(ingestion);

        ingestionJob.run(
                ingestion.getId(),
                fileData,
                filename,
                resolveContentType(file),
                documentType,
                strategy,
                chunkSize,
                overlap,
                conversationId,
                start
        );

        return IngestionResponseDto.started(ingestion.getId());
    }

    @Override
    public Resource getDocumentFile(UUID id) {
        return new ByteArrayResource(getDocumentBytes(id));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] getDocumentBytes(UUID id) {
        DocumentIngestion ingestion = findIngestion(id);
        if (ingestion.getFileData() == null || ingestion.getFileData().length == 0) {
            throw new IllegalArgumentException("Aucun fichier PDF stocke pour le document : " + id);
        }
        return ingestion.getFileData();
    }

    @Override
    public String getDocumentFilename(UUID id) {
        return findIngestion(id).getFilename();
    }

    @Override
    public String getDocumentContentType(UUID id) {
        DocumentIngestion ingestion = findIngestion(id);
        return ingestion.getContentType() != null ? ingestion.getContentType() : "application/pdf";
    }

    @Override
    @Transactional
    public void deleteDocument(UUID id) {
        DocumentIngestion ingestion = ingestionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document introuvable : " + id));

        int deletedChunks = chunkStorageService.deleteByIngestionId(id, ingestion.getDocumentType());
        ingestionRepository.delete(ingestion);

        log.info("Document {} supprime ({} chunks retires de {})",
                id, deletedChunks, ingestion.getDocumentType().getValue());
    }

    private Conversation resolveConversation(UUID conversationId) {
        if (conversationId == null) {
            return null;
        }
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation introuvable : " + conversationId
                ));
    }

    private DocumentIngestion findIngestion(UUID id) {
        return ingestionRepository.findWithFileDataById(id)
                .orElseThrow(() -> new IllegalArgumentException("Document introuvable : " + id));
    }

    private DocumentSummaryDto toSummary(DocumentIngestion ingestion) {
        return new DocumentSummaryDto(
                ingestion.getId(),
                ingestion.getFilename(),
                ingestion.getDocumentType(),
                ingestion.getChunkingStrategy(),
                ingestion.getChunkSize(),
                ingestion.getChunkCount(),
                ingestion.getStatus(),
                ingestion.getUploadedAt(),
                ingestion.getDurationMs(),
                ingestion.getErrorMessage()
        );
    }

    private void validatePdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Le fichier est vide");
        }

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Le fichier doit etre un PDF (.pdf)");
        }

        String contentType = file.getContentType();
        if (contentType != null && !contentType.equalsIgnoreCase("application/pdf")) {
            throw new IllegalArgumentException("Le type du fichier doit etre application/pdf");
        }

        byte[] header;
        try {
            header = file.getBytes();
        } catch (Exception e) {
            throw new IllegalArgumentException("Impossible de lire le fichier PDF", e);
        }
        if (header.length < 4 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F') {
            throw new IllegalArgumentException("Le contenu n'est pas un PDF valide");
        }
    }

    private String resolveFilename(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private String resolveContentType(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType != null && !contentType.isBlank() ? contentType : "application/pdf";
    }
}
