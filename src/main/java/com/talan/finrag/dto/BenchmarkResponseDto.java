package com.talan.finrag.dto;

import java.time.Instant;
import java.util.List;

public record BenchmarkResponseDto(
        Instant startedAt,
        Instant finishedAt,
        List<BenchmarkRunResultDto> results
) {
}
