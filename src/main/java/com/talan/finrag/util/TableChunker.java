package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TableChunker {

    // Dans les tableaux financiers (Bilan, Compte de Résultat...), la légende réelle des colonnes
    // (ex. "Brut | Amort. et Dépréc. | Net | Net") est souvent une ligne de données au sens
    // markdown, pas l'en-tête strict (ligne 0 + séparateur). Sans elle répétée dans chaque
    // sous-chunk, le LLM ne peut plus distinguer les colonnes sur un chunk isolé (ex. il confond
    // le Brut et le Net d'un total). On l'inclut donc dans l'en-tête répété via une heuristique
    // générique : toute ligne de tête sans aucun chiffre est une ligne de légende, pas une donnée.
    private static final int MAX_EXTRA_HEADER_ROWS = 8;

    public List<String> splitMarkdownTable(List<String> tableLines, int maxTableRows) {
        List<String> chunks = new ArrayList<>();
        if (tableLines.isEmpty()) {
            return chunks;
        }

        if (tableLines.size() <= 2) {
            chunks.add(String.join(System.lineSeparator(), tableLines));
            return chunks;
        }

        List<String> headerBlock = extractHeaderBlock(tableLines);
        List<String> dataRows = tableLines.subList(headerBlock.size(), tableLines.size());

        if (dataRows.size() <= maxTableRows) {
            chunks.add(String.join(System.lineSeparator(), tableLines));
            return chunks;
        }

        for (int start = 0; start < dataRows.size(); start += maxTableRows) {
            int end = Math.min(start + maxTableRows, dataRows.size());
            List<String> chunkLines = new ArrayList<>(headerBlock);
            chunkLines.addAll(dataRows.subList(start, end));
            chunks.add(String.join(System.lineSeparator(), chunkLines));
        }

        return chunks;
    }

    /**
     * Isole les lignes de tête d'un tableau markdown qui doivent être répétées dans chaque
     * sous-chunk : l'en-tête markdown strict (ligne 0 + séparateur) plus toute ligne de données
     * qui suit immédiatement et ne contient aucun chiffre (légende de colonnes telle que
     * "Brut | Amort. et Dépréc. | Net | Net", qui est une ligne de données au sens markdown mais
     * un en-tête au sens sémantique).
     */
    public List<String> extractHeaderBlock(List<String> tableLines) {
        List<String> headerBlock = new ArrayList<>();
        if (tableLines.isEmpty()) {
            return headerBlock;
        }
        if (tableLines.size() == 1) {
            headerBlock.add(tableLines.get(0));
            return headerBlock;
        }

        headerBlock.add(tableLines.get(0));
        headerBlock.add(tableLines.get(1));

        List<String> remaining = tableLines.subList(2, tableLines.size());
        int labelRowLimit = Math.min(MAX_EXTRA_HEADER_ROWS, remaining.size());
        int i = 0;
        while (i < labelRowLimit && !containsDigit(remaining.get(i))) {
            headerBlock.add(remaining.get(i));
            i++;
        }

        return headerBlock;
    }

    private boolean containsDigit(String line) {
        return line.chars().anyMatch(Character::isDigit);
    }
}
