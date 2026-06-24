package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;

@Component
public class ChunkIdGenerator {

    public String buildChunkId(String sourceName, String sectionTitle, int index) {
        return normalizeForId(sourceName) + "-" + normalizeForId(sectionTitle) + "-" + index;
    }

    public String normalizeSectionKey(String value) {
        return normalizeForId(value == null ? "section" : value);
    }

    private String normalizeForId(String value) {
        String normalized = Normalizer.normalize(value == null ? "chunk" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return normalized.isBlank() ? "chunk" : normalized;
    }
}
