package com.talan.finrag.dto;

import java.util.List;

public record QueryResponseDto(
        String answer,
        List<SourceDto> sources
) {}
