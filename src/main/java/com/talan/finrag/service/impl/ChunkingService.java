package com.talan.finrag.service.impl;

import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IMarkdownChunkerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkingService implements IChunkingService {

    private final IMarkdownChunkerService markdownChunkerService;

    @Override
    public List<Chunk> chunk(String markdown) {
        String normalized = markdownChunkerService.normalize(markdown);
        List<Chunk> extracted = markdownChunkerService.extractChunks(normalized);

        List<Chunk> chunks = new ArrayList<>();
        int id = 1;
        for (Chunk chunk : extracted) {
            chunks.add(new Chunk(id++, chunk.title(), chunk.content()));
        }

        log.debug("{} chunks générés", chunks.size());
        return chunks;
    }
}
