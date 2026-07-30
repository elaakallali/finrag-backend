package com.talan.finrag.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TableChunkerTest {

    private final TableChunker tableChunker = new TableChunker();

    @Test
    void splitMarkdownTable_repeatsColumnLabelRowInEveryChunk() {
        // Reproduit la structure réelle du "Bilan Actif" : la vraie légende des colonnes
        // (Brut / Amort. et Dépréc. / Net / Net) est une ligne de données markdown, pas l'en-tête
        // strict (ligne 0 + séparateur). Sans elle, un chunk isolé contenant juste "TOTAL ACTIF"
        // et 4 nombres ne permet plus de savoir lequel de ces nombres est le "Net" recherché.
        List<String> tableLines = List.of(
                "| | | | 31/12/2025 | 31/12/2025 | 31/12/2025 | 31/12/2024 |",
                "|---|---|---|---|---|---|---|",
                "| | Etat exprimé en | euros | Brut | Amort. et Dépréc. | Net | Net |",
                "| | Capital souscrit non appelé | ( I ) | | | | |",
                "| | Concessions brevets droits similaires | | 186 322 | 52 839 | 133 483 | 134 740 |",
                "| | Fonds commercial | | 586 903 | | 586 903 | 586 903 |",
                "| | Terrains | | 16 593 | 12 102 | 4 491 | 5 821 |",
                "| | Constructions | | 153 674 | 148 143 | 5 531 | 9 049 |",
                "| | TOTAL ACTIF (I à VI) | | 13 599 380 | 3 489 410 | 10 109 969 | 8 694 567 |"
        );

        List<String> chunks = tableChunker.splitMarkdownTable(tableLines, 3);

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk ->
                assertThat(chunk).contains("Brut", "Amort. et Dépréc.", "Net"));

        String totalActifChunk = chunks.stream()
                .filter(chunk -> chunk.contains("TOTAL ACTIF"))
                .findFirst()
                .orElseThrow();
        assertThat(totalActifChunk).contains("Brut").contains("10 109 969");
    }

    @Test
    void splitMarkdownTable_withoutSplitting_returnsTableUnchanged() {
        List<String> tableLines = List.of(
                "| Colonne A | Colonne B |",
                "|---|---|",
                "| valeur 1 | 42 |"
        );

        List<String> chunks = tableChunker.splitMarkdownTable(tableLines, 15);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).isEqualTo(String.join(System.lineSeparator(), tableLines));
    }
}
