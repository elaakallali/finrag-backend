package com.talan.finrag.dto;

import java.time.LocalDateTime;

public record IngestionHistoryDto(
        Long id,
        String documentName,
        String documentType,
        Integer chunkCount,
        String strategy,
        Integer maxTokens,
        Integer overlapTokens,
        Boolean dynamicMode,
        Boolean fileAvailable,
        LocalDateTime createdAt
) {}
