package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class SemanticChunkingService implements IChunkingService {

    private static final int MAX_CHUNK_SIZE = 1500;

    @Override
    public String getStrategyName() {
        return "SEMANTIC";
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

        String[] paragraphs =
                section.split("\\n\\s*\\n");

        StringBuilder current =
                new StringBuilder();

        for (String paragraph : paragraphs) {

            if (current.length()
                    + paragraph.length()
                    > MAX_CHUNK_SIZE) {

                if (!current.isEmpty()) {

                    chunks.add(
                            current.toString().trim()
                    );
                }

                current =
                        new StringBuilder();
            }

            current.append(paragraph)
                    .append("\n\n");
        }

        if (!current.isEmpty()) {

            chunks.add(
                    current.toString().trim()
            );
        }
    }
}
