package com.talan.finrag.dto;

import java.util.UUID;

public record IngestionResponseDto(
        boolean success,
        long timestamp,
        String error,
        UUID id,
        String document,
        Integer totalChunks,
        String documentType
) {
    public static IngestionResponseDto ok(
            long durationMs,
            UUID id,
            String document,
            int totalChunks,
            String documentType
    ) {
        return new IngestionResponseDto(true, durationMs, null, id, document, totalChunks, documentType);
    }

    public static IngestionResponseDto fail(long durationMs, String error) {
        return new IngestionResponseDto(false, durationMs, error, null, null, null, null);
    }

    /** Ingestion demarree en arriere-plan (le frontend s'abonne au WebSocket). */
    public static IngestionResponseDto started(UUID id) {
        return new IngestionResponseDto(true, 0, null, id, null, null, null);
    }
}
