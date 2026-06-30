package com.talan.finrag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "finrag.benchmark")
public record BenchmarkProperties(
        List<String> defaultStrategies,
        List<Integer> defaultChunkSizesTokens,
        double defaultOverlapRatio,
        int defaultTopK,
        String exportDirectory,
        String vectorStoreTable
) {}
