package com.talan.finrag.util;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.talan.finrag.dto.ChunkingConfig;
import org.springframework.stereotype.Component;

/**
 * Convertit une taille exprimée en tokens vers les unités utilisées par les
 * stratégies de chunking existantes (caractères, lignes de tableau).
 * <p>
 * Mesure le ratio caractères/token réel via jtokkit (encodage CL100K_BASE, l'approximation
 * standard en l'absence de tokenizer Llama distribué en Java) plutôt qu'une constante fixe :
 * mesuré sur un rapport financier réel, ce ratio vaut ~13,5 caractères/token, très supérieur à
 * l'ancienne hypothèse de 4 — celle-ci découpait les tableaux ~3x plus finement que le budget de
 * tokens demandé ne l'exigeait.
 */
@Component
public class TokenTextSizer {

    private static final Encoding ENCODING =
            Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

    private static final double FALLBACK_CHARS_PER_TOKEN = 4.0;
    private static final int SAMPLE_MAX_CHARS = 20_000;
    private static final double AVG_TABLE_ROW_CHARS = 60.0;
    private static final int MIN_TABLE_LINES = 3;

    double measureCharsPerToken(String sampleText) {
        if (sampleText == null || sampleText.isBlank()) {
            return FALLBACK_CHARS_PER_TOKEN;
        }
        String sample = sampleText.length() > SAMPLE_MAX_CHARS
                ? sampleText.substring(0, SAMPLE_MAX_CHARS)
                : sampleText;
        int tokenCount = ENCODING.countTokens(sample);
        return tokenCount == 0 ? FALLBACK_CHARS_PER_TOKEN : (double) sample.length() / tokenCount;
    }

    public int toMaxChars(ChunkingConfig config, String sampleText) {
        return (int) Math.round(config.maxTokens() * measureCharsPerToken(sampleText));
    }

    public int toOverlapChars(ChunkingConfig config, String sampleText) {
        return (int) Math.round(config.overlapTokens() * measureCharsPerToken(sampleText));
    }

    public int toMaxTableLines(ChunkingConfig config, String sampleText) {
        int lines = (int) Math.round(toMaxChars(config, sampleText) / AVG_TABLE_ROW_CHARS);
        return Math.max(MIN_TABLE_LINES, lines);
    }

    public int toOverlapTableLines(ChunkingConfig config, String sampleText) {
        return (int) Math.round(toMaxTableLines(config, sampleText) * config.overlapRatio());
    }
}
