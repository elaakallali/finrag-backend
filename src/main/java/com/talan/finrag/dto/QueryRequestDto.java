package com.talan.finrag.dto;

public record QueryRequestDto(
        String question,
        Integer topK
) {}
