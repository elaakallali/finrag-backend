package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.service.IChunkingStrategy;
import com.talan.finrag.util.ChunkFilter;
import com.talan.finrag.util.ChunkIdGenerator;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import com.talan.finrag.util.SectionBlock;
import com.talan.finrag.util.SectionSplitter;
import com.talan.finrag.util.TableChunker;
import com.talan.finrag.util.TextChunker;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class MarkdownChunkingStrategy implements IChunkingStrategy {

    private static final int MAX_TEXT_CHARS = 1200;
    private static final int TEXT_OVERLAP = 150;
    private static final int MAX_TABLE_ROWS = 15;

    private final SectionSplitter sectionSplitter;
    private final PageMetadataResolver pageMetadataResolver;
    private final TextChunker textChunker;
    private final TableChunker tableChunker;
    private final ChunkIdGenerator chunkIdGenerator;
    private final ChunkFilter chunkFilter;

    public MarkdownChunkingStrategy(
            SectionSplitter sectionSplitter,
            PageMetadataResolver pageMetadataResolver,
            TextChunker textChunker,
            TableChunker tableChunker,
            ChunkIdGenerator chunkIdGenerator,
            ChunkFilter chunkFilter
    ) {
        this.sectionSplitter = sectionSplitter;
        this.pageMetadataResolver = pageMetadataResolver;
        this.textChunker = textChunker;
        this.tableChunker = tableChunker;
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
            appendSectionChunks(chunks, section, sourceName, counter);
        }

        return chunkFilter.filterTinyTextChunks(chunkFilter.mergeSmallTextChunks(chunks, sourceName));
    }

    @Override
    public String getStrategyName() {
        return "markdown";
    }

    private void appendSectionChunks(
            List<DocumentChunkDto> chunks,
            SectionBlock section,
            String sourceName,
            AtomicInteger counter
    ) {
        String[] lines = section.content().split("\\R", -1);
        StringBuilder textBuffer = new StringBuilder();
        List<String> tableLines = new ArrayList<>();

        for (String rawLine : lines) {
            String line = rawLine == null ? "" : rawLine;
            String trimmed = line.trim();

            if ("<!-- image -->".equals(trimmed)) {
                flushTextBuffer(chunks, textBuffer, section, sourceName, counter);
                flushTableLines(chunks, tableLines, section, sourceName, counter);
                continue;
            }

            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                flushTextBuffer(chunks, textBuffer, section, sourceName, counter);
                tableLines.add(line);
                continue;
            }

            if (!tableLines.isEmpty()) {
                flushTableLines(chunks, tableLines, section, sourceName, counter);
            }

            textBuffer.append(line).append(System.lineSeparator());
        }

        flushTextBuffer(chunks, textBuffer, section, sourceName, counter);
        flushTableLines(chunks, tableLines, section, sourceName, counter);
    }

    private void flushTextBuffer(
            List<DocumentChunkDto> chunks,
            StringBuilder textBuffer,
            SectionBlock section,
            String sourceName,
            AtomicInteger counter
    ) {
        String text = textBuffer.toString().trim();
        if (text.isEmpty()) {
            textBuffer.setLength(0);
            return;
        }

        List<String> textParts = textChunker.splitTextContent(text, MAX_TEXT_CHARS, TEXT_OVERLAP);
        for (String part : textParts) {
            chunks.add(buildChunk(
                    sourceName,
                    section.title(),
                    "TEXT",
                    section.pageStart(),
                    section.pageEnd(),
                    part,
                    counter.getAndIncrement()
            ));
        }

        textBuffer.setLength(0);
    }

    private void flushTableLines(
            List<DocumentChunkDto> chunks,
            List<String> tableLines,
            SectionBlock section,
            String sourceName,
            AtomicInteger counter
    ) {
        if (tableLines.isEmpty()) {
            return;
        }

        List<String> tableChunks = tableChunker.splitMarkdownTable(tableLines, MAX_TABLE_ROWS);
        for (String tableChunk : tableChunks) {
            chunks.add(buildChunk(
                    sourceName,
                    section.title(),
                    "TABLE",
                    section.pageStart(),
                    section.pageEnd(),
                    tableChunk,
                    counter.getAndIncrement()
            ));
        }

        tableLines.clear();
    }

    private DocumentChunkDto buildChunk(
            String sourceName,
            String sectionTitle,
            String chunkType,
            Integer pageStart,
            Integer pageEnd,
            String content,
            int index
    ) {
        return DocumentChunkDto.builder()
                .chunkId(chunkIdGenerator.buildChunkId(sourceName, sectionTitle, index))
                .sourceName(sourceName)
                .sectionTitle(sectionTitle)
                .chunkType(chunkType)
                .pageStart(pageStart)
                .pageEnd(pageEnd)
                .content(content)
                .build();
    }
}
