package com.talan.finrag.dto;

import java.util.Map;

public record SearchResultDto(
        String content,
        Map<String, Object> metadata,
        Double score
) {}
