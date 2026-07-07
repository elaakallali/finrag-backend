package com.talan.finrag.enums;

public enum IngestionStep {
    QUEUED,
    PARSING,
    CHUNKING,
    EMBEDDING,
    STORING,
    DONE
}
