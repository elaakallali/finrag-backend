package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.util.TextChunker;
import com.talan.finrag.util.TokenTextSizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HeadingChunkingService implements IChunkingService {

    private final TextChunker textChunker;
    private final TokenTextSizer tokenTextSizer;

    @Override
    public String getStrategyName() {
        return "HEADING";
    }

    @Override
    public boolean supportsCustomSizing() {
        return true;
    }

    @Override
    public List<String> chunkDocument(String markdown) {

        List<String> chunks = new ArrayList<>();

        String[] sections =
                markdown.split("(?=## )");

        for (String section : sections) {

            section = section.trim();

            if (!section.isBlank()) {
                chunks.add(section);
            }
        }

        return chunks;
    }

    @Override
    public List<String> chunkDocument(String markdown, ChunkingConfig config) {
        int maxChars = tokenTextSizer.toMaxChars(config, markdown);
        int overlapChars = tokenTextSizer.toOverlapChars(config, markdown);

        List<String> chunks = new ArrayList<>();

        for (String section : markdown.split("(?=## )")) {
            section = section.trim();
            if (section.isBlank()) {
                continue;
            }

            if (section.length() <= maxChars) {
                chunks.add(section);
            } else {
                chunks.addAll(textChunker.splitTextContent(section, maxChars, overlapChars));
            }
        }

        return chunks;
    }
}
