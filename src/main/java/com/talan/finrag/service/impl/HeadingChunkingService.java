package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class HeadingChunkingService implements IChunkingService {

    @Override
    public String getStrategyName() {
        return "HEADING";
    }

    @Override
    public List<String> chunkDocument(String markdown) {
        List<String> chunks = new ArrayList<>();

        String[] sections = markdown.split("(?=## )");

        for (String section : sections) {
            section = section.trim();

            if (!section.isBlank()) {
                chunks.add(section);
            }
        }

        return chunks;
    }
}
