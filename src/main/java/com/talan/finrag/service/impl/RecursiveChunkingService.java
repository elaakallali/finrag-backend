package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.util.TextChunker;
import com.talan.finrag.util.TokenTextSizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RecursiveChunkingService implements IChunkingService {

    private static final int MAX_CHUNK_SIZE = 1500;

    private final TextChunker textChunker;
    private final TokenTextSizer tokenTextSizer;

    @Override
    public String getStrategyName() {
        return "RECURSIVE";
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

            splitRecursively(section, chunks, MAX_CHUNK_SIZE, 0);
        }

        return chunks;
    }

    @Override
    public List<String> chunkDocument(String markdown, ChunkingConfig config) {
        int maxChars = tokenTextSizer.toMaxChars(config, markdown);
        int overlapChars = tokenTextSizer.toOverlapChars(config, markdown);

        List<String> chunks = new ArrayList<>();

        for (String section : markdown.split("(?=## )")) {
            section = section.trim();
            if (section.isBlank()) {
                continue;
            }
            splitRecursively(section, chunks, maxChars, overlapChars);
        }

        return chunks;
    }

    private void splitRecursively(
            String text,
            List<String> chunks,
            int maxChars,
            int overlapChars
    ) {

        if (text.length() <= maxChars) {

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
                        > maxChars) {

                    splitRecursively(
                            current.toString(),
                            chunks,
                            maxChars,
                            overlapChars
                    );

                    current = new StringBuilder(textChunker.overlapTail(current.toString(), overlapChars));
                    if (!current.isEmpty()) {
                        current.append("\n\n");
                    }
                }

                current.append(paragraph)
                        .append("\n\n");
            }

            if (!current.isEmpty()) {

                splitRecursively(
                        current.toString(),
                        chunks,
                        maxChars,
                        overlapChars
                );
            }

            return;
        }

        splitByLines(text, chunks, maxChars, overlapChars);
    }

    private void splitByLines(
            String text,
            List<String> chunks,
            int maxChars,
            int overlapChars
    ) {

        String[] lines =
                text.split("\n");

        StringBuilder current =
                new StringBuilder();

        for (String line : lines) {

            if (current.length()
                    + line.length()
                    > maxChars) {

                chunks.add(current.toString());

                current = new StringBuilder(textChunker.overlapTail(current.toString(), overlapChars));
                if (!current.isEmpty()) {
                    current.append("\n");
                }
            }

            current.append(line)
                    .append("\n");
        }

        if (!current.isEmpty()) {

            chunks.add(current.toString());
        }
    }
}
