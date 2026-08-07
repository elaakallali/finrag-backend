package com.talan.finrag.dto;

import java.util.UUID;

public record IngestionResponseDto(
        boolean success,
        long timestamp,
        String error,
        int chunkCount,
        UUID conversationId,
        String documentName
) {
    public static IngestionResponseDto ok(long durationMs, int chunkCount, UUID conversationId, String documentName) {
        return new IngestionResponseDto(true, durationMs, null, chunkCount, conversationId, documentName);
    }

    public static IngestionResponseDto fail(long durationMs, String error) {
        return new IngestionResponseDto(false, durationMs, error, 0, null, null);
    }
}