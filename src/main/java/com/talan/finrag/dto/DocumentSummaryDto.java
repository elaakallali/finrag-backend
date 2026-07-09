package com.talan.finrag.dto;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStatus;

import java.time.Instant;
import java.util.UUID;

public record DocumentSummaryDto(
        UUID id,
        String filename,
        String documentType,
        String chunkingStrategy,
        Integer chunkSize,
        Integer chunkCount,
        String status,
        Instant uploadedAt,
        Long durationMs,
        String errorMessage
) {
    public DocumentSummaryDto(
            UUID id,
            String filename,
            DocumentType documentType,
            String chunkingStrategy,
            Integer chunkSize,
            Integer chunkCount,
            IngestionStatus status,
            Instant uploadedAt,
            Long durationMs,
            String errorMessage
    ) {
        this(
                id,
                filename,
                documentType.getValue(),
                chunkingStrategy,
                chunkSize,
                chunkCount,
                status.name().toLowerCase(),
                uploadedAt,
                durationMs,
                errorMessage
        );
    }
}
