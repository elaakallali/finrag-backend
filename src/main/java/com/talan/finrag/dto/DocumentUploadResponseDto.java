package com.talan.finrag.dto;

import java.util.List;

public record DocumentUploadResponseDto(
        String status,
        String document,
        int totalChunks,
        List<ChunkDto> chunks
) {}
