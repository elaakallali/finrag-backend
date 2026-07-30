package com.talan.finrag.dto;

public record SearchAnswerStreamEventDto(
        String type,
        String message,
        String answerChunk,
        ReportAnswerResponseDto response
) {
}
