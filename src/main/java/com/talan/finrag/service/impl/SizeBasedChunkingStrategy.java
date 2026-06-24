package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.service.IChunkingStrategy;
import com.talan.finrag.util.ChunkFilter;
import com.talan.finrag.util.ChunkIdGenerator;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import com.talan.finrag.util.SectionBlock;
import com.talan.finrag.util.SectionSplitter;
import com.talan.finrag.util.TextChunker;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class SizeBasedChunkingStrategy implements IChunkingStrategy {

    private static final int MAX_CHARS = 1000;
    private static final int OVERLAP = 120;

    private final SectionSplitter sectionSplitter;
    private final PageMetadataResolver pageMetadataResolver;
    private final TextChunker textChunker;
    private final ChunkIdGenerator chunkIdGenerator;
    private final ChunkFilter chunkFilter;

    public SizeBasedChunkingStrategy(
            SectionSplitter sectionSplitter,
            PageMetadataResolver pageMetadataResolver,
            TextChunker textChunker,
            ChunkIdGenerator chunkIdGenerator,
            ChunkFilter chunkFilter
    ) {
        this.sectionSplitter = sectionSplitter;
        this.pageMetadataResolver = pageMetadataResolver;
        this.textChunker = textChunker;
        this.chunkIdGenerator = chunkIdGenerator;
        this.chunkFilter = chunkFilter;
    }

    @Override
    public List<DocumentChunkDto> chunk(String content, String sourceName) {
        List<DocumentChunkDto> chunks = new ArrayList<>();
        if (content == null || content.isBlank()) {
            return chunks;
        }

        Map<String, List<PageRange>> inferredPageRanges = pageMetadataResolver.loadSectionPageRangesFromPages();
        List<SectionBlock> sections = sectionSplitter.splitIntoSections(content, inferredPageRanges);
        AtomicInteger counter = new AtomicInteger(1);

        for (SectionBlock section : sections) {
            List<String> parts = textChunker.splitTextContent(section.content(), MAX_CHARS, OVERLAP);
            for (String part : parts) {
                chunks.add(DocumentChunkDto.builder()
                        .chunkId(chunkIdGenerator.buildChunkId(sourceName, section.title(), counter.getAndIncrement()))
                        .sourceName(sourceName)
                        .sectionTitle(section.title())
                        .chunkType("TEXT")
                        .pageStart(section.pageStart())
                        .pageEnd(section.pageEnd())
                        .content(part)
                        .build());
            }
        }

        return chunkFilter.filterTinyTextChunks(chunkFilter.mergeSmallTextChunks(chunks, sourceName));
    }

    @Override
    public String getStrategyName() {
        return "size-based";
    }
}
