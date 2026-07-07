package com.talan.finrag.dto;

public record ChunkingConfig(int maxTokens, double overlapRatio) {

    public static final double DEFAULT_OVERLAP_RATIO = 0.15;

    public ChunkingConfig(int maxTokens) {
        this(maxTokens, DEFAULT_OVERLAP_RATIO);
    }

    public int overlapTokens() {
        return (int) Math.round(maxTokens * overlapRatio);
    }
}
