package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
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
    @Override
    public String getStrategyName() {
        return "TABLE_AWARE_V2";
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
}