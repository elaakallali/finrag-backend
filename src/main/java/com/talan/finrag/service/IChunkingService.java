package com.talan.finrag.service;

import com.talan.finrag.dto.ChunkingConfig;

import java.util.List;

public interface IChunkingService {

    String getStrategyName();

    List<String> chunkDocument(String markdown);

    /**
     * Variante paramétrable (taille en tokens + overlap) utilisée par le benchmark.
     * Par défaut, retombe sur le comportement historique non paramétrable.
     */
    default List<String> chunkDocument(String markdown, ChunkingConfig config) {
        return chunkDocument(markdown);
    }

    default boolean supportsCustomSizing() {
        return false;
    }
}
