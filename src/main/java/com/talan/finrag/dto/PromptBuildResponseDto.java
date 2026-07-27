package com.talan.finrag.dto;

import java.util.List;

public record PromptBuildResponseDto(
        String question,
        String prompt,
        List<PromptContextSourceDto> sources
) {
}
