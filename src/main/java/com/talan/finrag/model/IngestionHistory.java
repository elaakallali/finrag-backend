package com.talan.finrag.model;

import java.time.LocalDateTime;

public record IngestionHistory(
        Long id,
        String documentName,
        String documentType,
        Integer chunkCount,
        String strategy,
        Integer maxTokens,
        Integer overlapTokens,
        Boolean dynamicMode,
        String ingestionKey,
        String storedFilePath,
        String storedContentType,
        LocalDateTime createdAt
) {}
