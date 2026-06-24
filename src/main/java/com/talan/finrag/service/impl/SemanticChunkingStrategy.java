package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.service.IChunkingStrategy;
import com.talan.finrag.util.ChunkFilter;
import com.talan.finrag.util.ChunkIdGenerator;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import com.talan.finrag.util.SectionBlock;
import com.talan.finrag.util.SectionSplitter;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class SemanticChunkingStrategy implements IChunkingStrategy {

    private static final int MAX_CHARS = 1400;
    private static final int MIN_CHARS = 250;

    private final SectionSplitter sectionSplitter;
    private final PageMetadataResolver pageMetadataResolver;
    private final ChunkIdGenerator chunkIdGenerator;
    private final ChunkFilter chunkFilter;

    public SemanticChunkingStrategy(
            SectionSplitter sectionSplitter,
            PageMetadataResolver pageMetadataResolver,
            ChunkIdGenerator chunkIdGenerator,
            ChunkFilter chunkFilter
    ) {
        this.sectionSplitter = sectionSplitter;
        this.pageMetadataResolver = pageMetadataResolver;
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
            appendSemanticChunks(chunks, section, sourceName, counter);
        }

        return chunkFilter.filterTinyTextChunks(chunkFilter.mergeSmallTextChunks(chunks, sourceName));
    }

    @Override
    public String getStrategyName() {
        return "semantic";
    }

    private void appendSemanticChunks(
            List<DocumentChunkDto> chunks,
            SectionBlock section,
            String sourceName,
            AtomicInteger counter
    ) {
        List<String> blocks = splitIntoSemanticBlocks(section.content());
        StringBuilder current = new StringBuilder();

        for (String block : blocks) {
            if (current.length() == 0) {
                current.append(block);
                continue;
            }

            if (current.length() + 2 + block.length() <= MAX_CHARS) {
                current.append(System.lineSeparator()).append(System.lineSeparator()).append(block);
                continue;
            }

            if (current.length() >= MIN_CHARS) {
                chunks.add(buildChunk(section, sourceName, current.toString().trim(), counter.getAndIncrement()));
                current.setLength(0);
                current.append(block);
                continue;
            }

            current.append(System.lineSeparator()).append(System.lineSeparator()).append(block);
            chunks.add(buildChunk(section, sourceName, current.toString().trim(), counter.getAndIncrement()));
            current.setLength(0);
        }

        if (current.length() > 0) {
            chunks.add(buildChunk(section, sourceName, current.toString().trim(), counter.getAndIncrement()));
        }
    }

    private List<String> splitIntoSemanticBlocks(String content) {
        List<String> blocks = new ArrayList<>();
        String[] paragraphs = content.split("(?:\\R\\s*\\R)+");

        for (String paragraph : paragraphs) {
            String cleaned = paragraph == null ? "" : paragraph.trim();
            if (cleaned.isEmpty()) {
                continue;
            }

            if (isMarkdownTable(cleaned)) {
                blocks.add(cleaned);
                continue;
            }

            List<String> sentences = splitIntoSentences(cleaned);
            if (sentences.isEmpty()) {
                blocks.add(cleaned);
                continue;
            }

            StringBuilder paragraphChunk = new StringBuilder();
            for (String sentence : sentences) {
                if (paragraphChunk.length() == 0) {
                    paragraphChunk.append(sentence);
                    continue;
                }

                if (paragraphChunk.length() + 1 + sentence.length() <= MAX_CHARS / 2) {
                    paragraphChunk.append(' ').append(sentence);
                } else {
                    blocks.add(paragraphChunk.toString().trim());
                    paragraphChunk.setLength(0);
                    paragraphChunk.append(sentence);
                }
            }

            if (paragraphChunk.length() > 0) {
                blocks.add(paragraphChunk.toString().trim());
            }
        }

        return blocks;
    }

    private boolean isMarkdownTable(String text) {
        String[] lines = text.split("\\R");
        if (lines.length < 2) {
            return false;
        }
        int tableLikeLines = 0;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                tableLikeLines++;
            }
        }
        return tableLikeLines >= 2;
    }

    private List<String> splitIntoSentences(String text) {
        List<String> sentences = new ArrayList<>();
        String[] parts = text.split("(?<=[.!?;:])\\s+");
        for (String part : parts) {
            String cleaned = part == null ? "" : part.trim();
            if (!cleaned.isEmpty()) {
                sentences.add(cleaned);
            }
        }
        return sentences;
    }

    private DocumentChunkDto buildChunk(SectionBlock section, String sourceName, String content, int index) {
        return DocumentChunkDto.builder()
                .chunkId(chunkIdGenerator.buildChunkId(sourceName, section.title(), index))
                .sourceName(sourceName)
                .sectionTitle(section.title())
                .chunkType("TEXT")
                .pageStart(section.pageStart())
                .pageEnd(section.pageEnd())
                .content(content)
                .build();
    }
}
