package com.talan.finrag.dto;

import com.talan.finrag.enums.DocumentType;

public record PromptContextSourceDto(
        DocumentType documentType,
        String sourceName,
        Integer pageStart,
        Integer pageEnd,
        Double score,
        String excerpt
) {
}
