package com.talan.finrag.dto;

import java.util.List;

public record DocumentPageDto(
        List<DocumentSummaryDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {}
