package com.talan.finrag.util;

import com.talan.finrag.dto.ChunkingConfig;
import org.springframework.stereotype.Component;

/**
 * Convertit une taille exprimée en tokens vers les unités utilisées par les
 * stratégies de chunking existantes (caractères, lignes de tableau).
 * Heuristique : ~4 caractères par token (moyenne observée FR/EN), sans
 * dépendance externe à un tokenizer.
 */
@Component
public class TokenTextSizer {

    private static final double CHARS_PER_TOKEN = 4.0;
    private static final double AVG_TABLE_ROW_CHARS = 60.0;
    private static final int MIN_TABLE_LINES = 3;

    public int toMaxChars(ChunkingConfig config) {
        return (int) Math.round(config.maxTokens() * CHARS_PER_TOKEN);
    }

    public int toOverlapChars(ChunkingConfig config) {
        return (int) Math.round(config.overlapTokens() * CHARS_PER_TOKEN);
    }

    public int toMaxTableLines(ChunkingConfig config) {
        int lines = (int) Math.round(toMaxChars(config) / AVG_TABLE_ROW_CHARS);
        return Math.max(MIN_TABLE_LINES, lines);
    }

    public int toOverlapTableLines(ChunkingConfig config) {
        return (int) Math.round(toMaxTableLines(config) * config.overlapRatio());
    }
}
