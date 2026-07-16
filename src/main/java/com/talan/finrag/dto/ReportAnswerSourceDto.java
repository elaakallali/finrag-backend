package com.talan.finrag.dto;

public record ReportAnswerSourceDto(
        String sourceName,
        Integer pageStart,
        Integer pageEnd,
        Double score,
        String excerpt
) {}
