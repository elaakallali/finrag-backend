package com.talan.finrag.dto;

import com.talan.finrag.enums.DocumentType;

import java.util.Map;

public record SearchResultDto(
        String content,
        Map<String, Object> metadata,
        Double score,
        DocumentType documentType
) {}
