package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class TableAwareChunkingService implements IChunkingService {

    private static final int MAX_LINES_PER_CHUNK = 20;
    @Override
    public String getStrategyName() {
        return "TABLE_AWARE";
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
}
