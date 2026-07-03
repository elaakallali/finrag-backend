package com.talan.finrag.dto;

public record IngestionProgressResponseDto(
        String jobId,
        String status,
        String stage,
        String documentName,
        Boolean success,
        Long timestamp,
        String error,
        Integer chunkCount
) {
}
