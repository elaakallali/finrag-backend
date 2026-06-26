package com.talan.finrag.dto;

import com.talan.finrag.model.Chunk;

import java.util.List;

public record DocumentUploadResponseDto(
        String status,
        String document,
        int totalChunks,
        List<Chunk> chunks
) {}
