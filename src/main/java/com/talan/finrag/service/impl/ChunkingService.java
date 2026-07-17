package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IMarkdownChunkerService;
import com.talan.finrag.util.TextChunker;
import com.talan.finrag.util.TokenTextSizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChunkingService implements IChunkingService {

    private final IMarkdownChunkerService markdownChunkerService;
    private final TextChunker textChunker;
    private final TokenTextSizer tokenTextSizer;

    @Override
    public String getStrategyName() {
        return "MIXED";
    }

    @Override
    public boolean supportsCustomSizing() {
        return true;
    }

    @Override
    public List<String> chunkDocument(String markdown) {
        return markdownChunkerService.splitByHeading(markdown);
    }

    @Override
    public List<String> chunkDocument(String markdown, ChunkingConfig config) {
        int maxChars = tokenTextSizer.toMaxChars(config, markdown);
        int overlapChars = tokenTextSizer.toOverlapChars(config, markdown);

        List<String> chunks = new ArrayList<>();
        for (String section : markdownChunkerService.splitByHeading(markdown)) {
            if (section.length() <= maxChars) {
                chunks.add(section);
            } else {
                chunks.addAll(textChunker.splitTextContent(section, maxChars, overlapChars));
            }
        }
        return chunks;
    }
}
