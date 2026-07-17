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
public class TableAwareChunkingServiceV2 implements IChunkingService {

    private final TableChunker tableChunker;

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
        int maxLines = tokenTextSizer.toMaxTableLines(config, markdown);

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

        // La légende de colonnes (ex. "Brut | Amort. | Net") doit être répétée dans chaque
        // sous-chunk au même titre que le titre de section, sinon un chunk isolé sur une ligne de
        // total ne permet plus de savoir quelle colonne représente quelle valeur.
        List<String> headerBlock = tableChunker.extractHeaderBlock(tableLines);
        int dataStart = Math.min(headerBlock.size(), tableLines.size());
        List<String> dataRows = tableLines.subList(dataStart, tableLines.size());

        StringBuilder current = new StringBuilder();
        appendHeader(current, title, headerBlock);
        boolean hasData = false;

        for (String line : dataRows) {

            if (isFinancialBoundary(line) && hasData) {

                chunks.add(
                        current.toString()
                );

                current = new StringBuilder();
                appendHeader(current, title, headerBlock);
                hasData = false;
            }

            current.append(line)
                    .append("\n");

            hasData = true;
        }

        chunks.add(
                current.toString()
        );
    }

    private void appendHeader(StringBuilder sb, String title, List<String> headerBlock) {
        sb.append(title).append("\n\n");
        for (String line : headerBlock) {
            sb.append(line).append("\n");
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

        // Même correction que le splitTable() sans taille personnalisée : répéter la légende de
        // colonnes (headerBlock), pas seulement le titre de section, dans chaque sous-chunk.
        List<String> headerBlock = tableChunker.extractHeaderBlock(tableLines);
        int dataStart = Math.min(headerBlock.size(), tableLines.size());
        List<String> dataRows = tableLines.subList(dataStart, tableLines.size());

        StringBuilder current = new StringBuilder();
        appendHeader(current, title, headerBlock);
        int count = 0;
        boolean hasData = false;

        for (String line : dataRows) {

            boolean shouldBreak =
                    (isFinancialBoundary(line) && hasData)
                            || count >= maxLinesPerChunk;

            if (shouldBreak) {

                chunks.add(
                        current.toString()
                );

                current = new StringBuilder();
                appendHeader(current, title, headerBlock);
                count = 0;
                hasData = false;
            }

            current.append(line)
                    .append("\n");

            count++;
            hasData = true;
        }

        chunks.add(
                current.toString()
        );
    }
}