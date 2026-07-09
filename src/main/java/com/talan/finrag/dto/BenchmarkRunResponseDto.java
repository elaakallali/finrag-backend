package com.talan.finrag.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record BenchmarkRunResponseDto(
        String runId,
        String documentName,
        Instant startedAt,
        Instant finishedAt,
        List<BenchmarkConfigResultDto> results,
        BenchmarkConfigResultDto optimalConfiguration
) {}
