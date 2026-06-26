package com.talan.finrag.enums;

import java.util.Arrays;

public enum DocumentType {

    REPORT("report"),
    REGULATION("regulation");

    private final String value;

    DocumentType(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static DocumentType fromValue(String value) {
        if (value == null || value.isBlank()) {
            return REPORT;
        }
        return Arrays.stream(values())
                .filter(type -> type.value.equalsIgnoreCase(value) || type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown document type: " + value));
    }
}
