package com.talan.finrag.dto;

import java.util.List;

public record ReportAnswerResponseDto(
        String answer,
        List<ReportAnswerSourceDto> sources
) {}
