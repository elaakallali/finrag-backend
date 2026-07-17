package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.util.TokenTextSizer;
import com.talan.finrag.util.TableChunker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TableAwareChunkingService implements IChunkingService {

    private static final int MAX_LINES_PER_CHUNK = 20;

    private final TokenTextSizer tokenTextSizer;
    private final TableChunker tableChunker;

    @Override
    public String getStrategyName() {
        return "TABLE_AWARE";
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

            if (section.isBlank()) {
                continue;
            }

            processSection(section, chunks);
        }

        return chunks;
    }

    @Override
    public List<String> chunkDocument(String markdown, ChunkingConfig config) {
        int maxLines = tokenTextSizer.toMaxTableLines(config, markdown);
        int overlapLines = tokenTextSizer.toOverlapTableLines(config, markdown);

        List<String> chunks = new ArrayList<>();

        for (String section : markdown.split("(?=## )")) {
            section = section.trim();
            if (section.isBlank()) {
                continue;
            }
            processSection(section, chunks, maxLines, overlapLines);
        }

        return chunks;
    }

    private void processSection(
            String section,
            List<String> chunks
    ) {

        String[] lines =
                section.split("\n");

        String title =
                lines[0];

        List<String> tableLines =
                new ArrayList<>();

        for (String line : lines) {

            if (line.trim().startsWith("|")) {

                tableLines.add(line);

            }
        }

        if (tableLines.isEmpty()) {

            chunks.add(section);
            return;
        }

        splitTable(
                title,
                tableLines,
                chunks
        );
    }

    private void splitTable(
            String title,
            List<String> tableLines,
            List<String> chunks
    ) {

        // Délègue à TableChunker pour que la légende de colonnes (ex. "Brut | Amort. | Net")
        // soit répétée dans chaque sous-chunk, pas seulement le titre de section.
        List<String> tableChunks = tableChunker.splitMarkdownTable(tableLines, MAX_LINES_PER_CHUNK);

        for (String tableChunk : tableChunks) {
            chunks.add(title + "\n\n" + tableChunk);
        }
    }

    private void processSection(
            String section,
            List<String> chunks,
            int maxLinesPerChunk,
            int overlapLines
    ) {

        String[] lines =
                section.split("\n");

        String title =
                lines[0];

        List<String> tableLines =
                new ArrayList<>();

        for (String line : lines) {

            if (line.trim().startsWith("|")) {

                tableLines.add(line);

            }
        }

        if (tableLines.isEmpty()) {

            chunks.add(section);
            return;
        }

        splitTable(
                title,
                tableLines,
                chunks,
                maxLinesPerChunk,
                overlapLines
        );
    }

    private void splitTable(
            String title,
            List<String> tableLines,
            List<String> chunks,
            int maxLinesPerChunk,
            int overlapLines
    ) {

        // Même correction que le splitTable() sans overlap : répéter la légende de colonnes
        // (headerBlock), pas seulement le titre de section, dans chaque sous-chunk.
        List<String> headerBlock = tableChunker.extractHeaderBlock(tableLines);
        int dataStart = Math.min(headerBlock.size(), tableLines.size());
        List<String> dataRows = tableLines.subList(dataStart, tableLines.size());

        if (dataRows.isEmpty()) {
            chunks.add(title + "\n\n" + String.join("\n", headerBlock));
            return;
        }

        int index = 0;

        while (index < dataRows.size()) {

            StringBuilder current = new StringBuilder();
            current.append(title).append("\n\n");
            for (String headerLine : headerBlock) {
                current.append(headerLine).append("\n");
            }

            int end = Math.min(index + maxLinesPerChunk, dataRows.size());
            for (int i = index; i < end; i++) {
                current.append(dataRows.get(i)).append("\n");
            }

            chunks.add(current.toString());

            if (end >= dataRows.size()) {
                break;
            }

            index = end - overlapLines;
            if (index <= 0) {
                index = end;
            }
        }
    }
}
