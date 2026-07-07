package com.talan.finrag.service.impl;

import com.talan.finrag.dto.FinancialTestCase;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Charge un jeu de questions de benchmark depuis un fichier Excel (.xlsx/.xls).
 * Les colonnes sont repérées par le texte de leur en-tête, pas par leur position :
 * l'ordre des colonnes n'a pas d'impact. La ligne d'en-tête elle-même est détectée
 * dynamiquement en scannant les premières lignes (certains exports ont des lignes
 * de titre/bannière au-dessus du vrai tableau), pas supposée être la ligne 1.
 * Si aucune colonne "comportement attendu" n'existe, elle est déduite dynamiquement :
 * une ligne sans page source est considérée hors-contexte (out_of_scope).
 */
@Slf4j
@Component
public class ExcelQuestionSetLoader {

    private static final int MAX_HEADER_SCAN_ROWS = 20;

    private static final Map<String, List<String>> COLUMN_SYNONYMS = Map.of(
            "id", List.of("#", "id"),
            "category", List.of("categorie", "category"),
            "question", List.of("question"),
            "expectedAnswer", List.of("reponse attendue", "expected answer", "expected_answer"),
            "sourcePages", List.of("page(s) source", "pages source", "source_pages"),
            "difficulty", List.of("difficulte", "difficulty"),
            "expectedBehavior", List.of("comportement attendu", "expected behavior", "expected_behavior")
    );

    private record HeaderMatch(int rowIndex, Map<String, Integer> columnIndexes) {}

    public List<FinancialTestCase> load(InputStream excelStream) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(excelStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();

            HeaderMatch header = findHeaderRow(sheet, formatter);
            if (header == null) {
                throw new IllegalArgumentException(
                        "Colonnes introuvables dans le fichier Excel : il faut au minimum 'Question' et "
                                + "'Réponse Attendue' sur une même ligne, dans les " + MAX_HEADER_SCAN_ROWS + " premières lignes.");
            }

            List<FinancialTestCase> cases = new ArrayList<>();
            int autoId = 0;
            for (int r = header.rowIndex() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || isBlankRow(row, formatter)) {
                    continue;
                }
                autoId++;
                cases.add(toTestCase(row, formatter, header.columnIndexes(), autoId));
            }
            log.info("Chargement Excel : {} cas de test extraits (en-tête détecté ligne {})", cases.size(), header.rowIndex() + 1);
            return cases;
        }
    }

    private HeaderMatch findHeaderRow(Sheet sheet, DataFormatter formatter) {
        int lastRowToScan = Math.min(sheet.getLastRowNum(), sheet.getFirstRowNum() + MAX_HEADER_SCAN_ROWS);
        for (int r = sheet.getFirstRowNum(); r <= lastRowToScan; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            Map<String, Integer> columnIndexes = mapColumnIndexes(row, formatter);
            if (columnIndexes.containsKey("question") && columnIndexes.containsKey("expectedAnswer")) {
                return new HeaderMatch(r, columnIndexes);
            }
        }
        return null;
    }

    private FinancialTestCase toTestCase(Row row, DataFormatter formatter, Map<String, Integer> columns, int autoId) {
        String question = readCell(row, formatter, columns, "question");
        String expectedAnswer = readCell(row, formatter, columns, "expectedAnswer");
        String category = readCell(row, formatter, columns, "category");
        String sourcePages = readCell(row, formatter, columns, "sourcePages");
        String difficulty = readCell(row, formatter, columns, "difficulty");
        String expectedBehavior = readCell(row, formatter, columns, "expectedBehavior");
        String idText = readCell(row, formatter, columns, "id");

        int id = parseIdOrDefault(idText, autoId);
        if (expectedBehavior.isBlank()) {
            expectedBehavior = (sourcePages.isBlank() || sourcePages.equals("-")) ? "out_of_scope" : "answer_with_source";
        }

        return new FinancialTestCase(id, category, question, expectedAnswer, sourcePages, difficulty, expectedBehavior);
    }

    private int parseIdOrDefault(String idText, int fallback) {
        try {
            return (int) Double.parseDouble(idText.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String readCell(Row row, DataFormatter formatter, Map<String, Integer> columns, String key) {
        Integer index = columns.get(key);
        if (index == null) {
            return "";
        }
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private boolean isBlankRow(Row row, DataFormatter formatter) {
        for (Cell cell : row) {
            if (!formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Integer> mapColumnIndexes(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> result = new HashMap<>();
        for (Cell cell : headerRow) {
            String header = normalize(formatter.formatCellValue(cell));
            for (Map.Entry<String, List<String>> entry : COLUMN_SYNONYMS.entrySet()) {
                if (entry.getValue().contains(header)) {
                    result.put(entry.getKey(), cell.getColumnIndex());
                }
            }
        }
        return result;
    }

    private String normalize(String text) {
        String lower = text.trim().toLowerCase(Locale.FRENCH).replaceAll("\\s+", " ");
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
