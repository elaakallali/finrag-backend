package com.talan.finrag.dto;

public record IngestionResponseDto(
        boolean success,
        long timestamp,
        String error
) {
    public static IngestionResponseDto ok(long durationMs) {
        return new IngestionResponseDto(true, durationMs, null);
    }

    public static IngestionResponseDto fail(long durationMs, String error) {
        return new IngestionResponseDto(false, durationMs, error);
    }
}
