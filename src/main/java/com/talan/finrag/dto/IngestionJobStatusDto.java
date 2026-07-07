package com.talan.finrag.dto;

import com.talan.finrag.enums.IngestionStep;

import java.time.Instant;

public record IngestionJobStatusDto(
        String jobId,
        String documentName,
        IngestionStep step,
        boolean failed,
        String errorMessage,
        Long historyId,
        Instant updatedAt
) {}
