package com.talan.finrag.dto;

public record IngestionResponseDto(
        boolean success,
        long timestamp,
        String error,
        Integer chunkCount
) {
    public static IngestionResponseDto ok(long durationMs, int chunkCount) {
        return new IngestionResponseDto(true, durationMs, null, chunkCount);
    }

    public static IngestionResponseDto fail(long durationMs, String error) {
        return new IngestionResponseDto(false, durationMs, error, null);
    }
}
