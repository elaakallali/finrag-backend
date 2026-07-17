package com.talan.finrag.dto;

public record SourceDto(
        String filename,
        String section,
        Double score,
        String store
) {}
