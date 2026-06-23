package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class RecursiveChunkingService implements IChunkingService {

    private static final int MAX_CHUNK_SIZE = 1500;
    
    @Override
    public String getStrategyName() {
        return "RECURSIVE";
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

            splitRecursively(section, chunks);
        }

        return chunks;
    }

    private void splitRecursively(
            String text,
            List<String> chunks
    ) {

        if (text.length() <= MAX_CHUNK_SIZE) {

            chunks.add(text);
            return;
        }

        String[] paragraphs =
                text.split("\n\n");

        if (paragraphs.length > 1) {

            StringBuilder current =
                    new StringBuilder();

            for (String paragraph : paragraphs) {

                if (current.length()
                        + paragraph.length()
                        > MAX_CHUNK_SIZE) {

                    splitRecursively(
                            current.toString(),
                            chunks
                    );

                    current = new StringBuilder();
                }

                current.append(paragraph)
                        .append("\n\n");
            }

            if (!current.isEmpty()) {

                splitRecursively(
                        current.toString(),
                        chunks
                );
            }

            return;
        }

        splitByLines(text, chunks);
    }

    private void splitByLines(
            String text,
            List<String> chunks
    ) {

        String[] lines =
                text.split("\n");

        StringBuilder current =
                new StringBuilder();

        for (String line : lines) {

            if (current.length()
                    + line.length()
                    > MAX_CHUNK_SIZE) {

                chunks.add(current.toString());

                current = new StringBuilder();
            }

            current.append(line)
                    .append("\n");
        }

        if (!current.isEmpty()) {

            chunks.add(current.toString());
        }
    }
}