package com.talan.finrag.dto;

import java.util.List;

public record RagQueryResponseDto(
        String answer,
        List<SourceDto> sources,
        String prompt
) {}
