package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ChunkingOrchestrator {

    private final ChunkingStrategyFactory chunkingStrategyFactory;

    public List<String> chunk(String markdown, String strategy, int chunkSize, int overlap) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize doit etre superieur a 0");
        }
        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("overlap doit etre positif et inferieur a chunkSize");
        }

        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = chunkingService.chunkDocument(markdown);

        List<String> chunks = new ArrayList<>();
        for (String section : sections) {
            String trimmed = section == null ? "" : section.trim();
            if (trimmed.isBlank()) {
                continue;
            }
            chunks.addAll(splitSectionByTokens(trimmed, chunkSize, overlap));
        }
        return chunks;
    }

    public String buildChunkConfig(String strategy, int chunkSize, int overlap) {
        return strategy.toUpperCase() + "_" + chunkSize + "_" + overlap;
    }

    private List<String> splitSectionByTokens(String section, int chunkSize, int overlap) {
        List<String> chunks = new ArrayList<>();
        List<String> tokens = Arrays.stream(section.split("\\s+"))
                .filter(token -> !token.isBlank())
                .toList();

        if (tokens.isEmpty()) {
            return chunks;
        }

        int start = 0;
        while (start < tokens.size()) {
            int end = Math.min(start + chunkSize, tokens.size());
            chunks.add(String.join(" ", tokens.subList(start, end)));

            if (end >= tokens.size()) {
                break;
            }
            int nextStart = end - overlap;
            start = nextStart <= start ? end : nextStart;
        }

        return chunks;
    }
}
