package com.talan.finrag.service.impl;

import com.talan.finrag.util.TableChunker;
import com.talan.finrag.util.TokenTextSizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TableAwareChunkingServiceV2Test {

    private final TableAwareChunkingServiceV2 service =
            new TableAwareChunkingServiceV2(new TableChunker(), new TokenTextSizer());

    @Test
    void chunkDocument_repeatsColumnLabelRowAcrossFinancialBoundaries() {
        String markdown = """
                ## Bilan Actif

                | | | | 31/12/2025 | 31/12/2025 | 31/12/2025 | 31/12/2024 |
                |---|---|---|---|---|---|---|
                | | Etat exprimé en | euros | Brut | Amort. et Dépréc. | Net | Net |
                | | Frais d'établissement | | | | | |
                | | IMMOBILISATIONS INCORPORELLES | | | | | |
                | | Concessions brevets | | 186 322 | 52 839 | 133 483 | 134 740 |
                | | IMMOBILISATIONS CORPORELLES | | | | | |
                | | Terrains | | 16 593 | 12 102 | 4 491 | 5 821 |
                | | TOTAL ACTIF (I à VI) | | 13 599 380 | 3 489 410 | 10 109 969 | 8 694 567 |
                """;

        List<String> chunks = service.chunkDocument(markdown);

        List<String> tableChunks = chunks.stream().filter(c -> c.contains("|")).toList();
        assertThat(tableChunks).hasSizeGreaterThan(1);
        assertThat(tableChunks).allSatisfy(chunk -> assertThat(chunk).contains("Brut", "Net"));

        String totalActifChunk = tableChunks.stream()
                .filter(c -> c.contains("TOTAL ACTIF"))
                .findFirst()
                .orElseThrow();
        assertThat(totalActifChunk).contains("10 109 969");
    }
}
