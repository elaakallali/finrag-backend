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
public class TableAwareChunkingServiceV2 implements IChunkingService {

    private static final String[] FINANCIAL_KEYWORDS = {
            "IMMOBILISATIONS",
            "STOCKS",
            "CREANCES",
            "DETTES",
            "PROVISIONS",
            "DISPONIBILITES",
            "CAPITAUX PROPRES"
    };

    private final TokenTextSizer tokenTextSizer;

    @Override
    public String getStrategyName() {
        return "TABLE_AWARE_V2";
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

        List<String> chunks = new ArrayList<>();
        for (String section : markdown.split("(?=## )")) {
            section = section.trim();
            if (section.isBlank()) {
                continue;
            }
            processSection(section, chunks, maxLines);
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

    private boolean isFinancialBoundary(String line) {

        String upperLine = line.toUpperCase();

        for (String keyword : FINANCIAL_KEYWORDS) {

            if (upperLine.contains(keyword)) {
                return true;
            }
        }

        return false;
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

        for (String line : tableLines) {

            if (isFinancialBoundary(line)
                    && current.length() > title.length() + 5) {

                chunks.add(
                        current.toString()
                );

                current =
                        new StringBuilder();

                current.append(title)
                        .append("\n\n");
            }

            current.append(line)
                    .append("\n");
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
            int maxLinesPerChunk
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
                maxLinesPerChunk
        );
    }

    private void splitTable(
            String title,
            List<String> tableLines,
            List<String> chunks,
            int maxLinesPerChunk
    ) {

        StringBuilder current =
                new StringBuilder();

        current.append(title)
                .append("\n\n");

        int count = 0;

        for (String line : tableLines) {

            boolean shouldBreak =
                    (isFinancialBoundary(line) && current.length() > title.length() + 5)
                            || count >= maxLinesPerChunk;

            if (shouldBreak) {

                chunks.add(
                        current.toString()
                );

                current =
                        new StringBuilder();

                current.append(title)
                        .append("\n\n");

                count = 0;
            }

            current.append(line)
                    .append("\n");

            count++;
        }

        if (!current.isEmpty()) {

            chunks.add(
                    current.toString()
            );
        }
    }
}