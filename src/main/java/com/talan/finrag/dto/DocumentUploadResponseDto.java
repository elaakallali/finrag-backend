package com.talan.finrag.dto;

import com.talan.finrag.model.Chunk;

import java.util.List;
import java.util.UUID;

public record DocumentUploadResponseDto(
        String status,
        String document,
        int totalChunks,
        List<Chunk> chunks,
        UUID conversationId
) {}