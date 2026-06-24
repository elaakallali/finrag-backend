package com.talan.finrag.enums;

import java.util.Arrays;

public enum ChunkingStrategyType {

    MARKDOWN("markdown"),
    TABLE_AWARE("table-aware"),
    SEMANTIC("semantic"),
    SIZE_BASED("size-based");

    private final String value;

    ChunkingStrategyType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ChunkingStrategyType fromValue(String value) {
        if (value == null || value.isBlank()) {
            return MARKDOWN;
        }
        if ("fixed-size".equalsIgnoreCase(value)) {
            return SIZE_BASED;
        }
        return Arrays.stream(values())
                .filter(type -> type.value.equalsIgnoreCase(value) || type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown chunking strategy: " + value));
    }
}
