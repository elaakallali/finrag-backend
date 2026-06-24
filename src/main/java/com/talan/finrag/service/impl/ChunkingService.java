package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IMarkdownChunkerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ChunkingService implements IChunkingService {

    private final IMarkdownChunkerService markdownChunkerService;

    @Override
    public String getStrategyName() {
        return "MIXED";
    }

    @Override
    public List<String> chunkDocument(String markdown) {
        return markdownChunkerService.splitByHeading(markdown);
    }
}
