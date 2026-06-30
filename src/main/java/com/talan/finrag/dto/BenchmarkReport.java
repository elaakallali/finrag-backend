package com.talan.finrag.dto;

import java.time.Instant;
import java.util.List;

public record BenchmarkReport(
        String runId,
        String documentName,
        Instant startedAt,
        Instant finishedAt,
        List<BenchmarkCombinationResult> results,
        BenchmarkCombinationResult best
) {}
