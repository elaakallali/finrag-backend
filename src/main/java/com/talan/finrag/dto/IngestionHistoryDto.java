package com.talan.finrag.dto;

import java.time.Instant;

public record IngestionHistoryDto(
        Long id,
        String documentName,
        String regulationType,
        String strategy,
        int chunkCount,
        boolean success,
        String errorMessage,
        Instant createdAt
) {}
