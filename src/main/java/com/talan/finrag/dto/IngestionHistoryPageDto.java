package com.talan.finrag.dto;

import java.util.List;

public record IngestionHistoryPageDto(
        List<IngestionHistoryDto> content,
        long totalElements,
        int page,
        int size
) {}
