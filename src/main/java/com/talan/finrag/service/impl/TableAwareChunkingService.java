package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.util.TokenTextSizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TableAwareChunkingService implements IChunkingService {

    private static final int MAX_LINES_PER_CHUNK = 20;

    private final TokenTextSizer tokenTextSizer;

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
        int maxLines = tokenTextSizer.toMaxTableLines(config);
        int overlapLines = tokenTextSizer.toOverlapTableLines(config);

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

        StringBuilder current =
                new StringBuilder();

        current.append(title)
                .append("\n\n");

        int count = 0;

        for (String line : tableLines) {

            current.append(line)
                    .append("\n");

            count++;

            if (count >= MAX_LINES_PER_CHUNK) {

                chunks.add(
                        current.toString()
                );

                current =
                        new StringBuilder();

                current.append(title)
                        .append("\n\n");

                count = 0;
            }
        }

        if (!current.isEmpty()) {

            chunks.add(
                    current.toString()
            );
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

        int index = 0;

        while (index < tableLines.size()) {

            StringBuilder current = new StringBuilder();
            current.append(title).append("\n\n");

            int end = Math.min(index + maxLinesPerChunk, tableLines.size());
            for (int i = index; i < end; i++) {
                current.append(tableLines.get(i)).append("\n");
            }

            chunks.add(current.toString());

            if (end >= tableLines.size()) {
                break;
            }

            index = end - overlapLines;
            if (index <= 0) {
                index = end;
            }
        }
    }
}
