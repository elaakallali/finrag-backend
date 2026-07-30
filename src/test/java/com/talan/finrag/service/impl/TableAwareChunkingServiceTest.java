package com.talan.finrag.service.impl;

import com.talan.finrag.util.TableChunker;
import com.talan.finrag.util.TokenTextSizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TableAwareChunkingServiceTest {

    private final TableAwareChunkingService service =
            new TableAwareChunkingService(new TokenTextSizer(), new TableChunker());

    @Test
    void chunkDocument_repeatsColumnLabelRowInEveryTableChunk() {
        String markdown = buildBilanActifMarkdown();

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

    private String buildBilanActifMarkdown() {
        StringBuilder sb = new StringBuilder("## Bilan Actif\n\n");
        sb.append("| | | | 31/12/2025 | 31/12/2025 | 31/12/2025 | 31/12/2024 |\n");
        sb.append("|---|---|---|---|---|---|---|\n");
        sb.append("| | Etat exprimé en | euros | Brut | Amort. et Dépréc. | Net | Net |\n");
        for (int i = 0; i < 25; i++) {
            sb.append("| | Ligne ").append(i).append(" | | 100 | 10 | 90 | 80 |\n");
        }
        sb.append("| | TOTAL ACTIF (I à VI) | | 13 599 380 | 3 489 410 | 10 109 969 | 8 694 567 |\n");
        return sb.toString();
    }
}
