package com.talan.finrag.dto;

public record ChunkDto(
        String chunkId,
        String section,
        int ordre,
        int nbCaracteres,
        String contenu
) {}
