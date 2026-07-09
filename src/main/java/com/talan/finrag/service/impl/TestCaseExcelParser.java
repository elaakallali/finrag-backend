package com.talan.finrag.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.model.BenchmarkTestCase;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class TestCaseExcelParser {

    private static final DataFormatter DATA_FORMATTER = new DataFormatter();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<BenchmarkTestCase> parse(MultipartFile questionsFile) throws Exception {
        try (InputStream inputStream = questionsFile.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            Sheet exportJsonSheet = workbook.getSheet("Export JSON");
            if (exportJsonSheet != null) {
                List<BenchmarkTestCase> fromJson = parseExportJsonSheet(exportJsonSheet);
                if (!fromJson.isEmpty()) {
                    return fromJson;
                }
            }

            Sheet testSheet = workbook.getSheet("Cas Tests FinRAG");
            if (testSheet == null) {
                throw new IllegalArgumentException("Feuille 'Cas Tests FinRAG' introuvable dans le fichier Excel");
            }
            return parseTestSheet(testSheet);
        }
    }

    private List<BenchmarkTestCase> parseExportJsonSheet(Sheet sheet) throws Exception {
        StringBuilder jsonBuilder = new StringBuilder();
        for (int rowIndex = 2; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            String line = readCell(row, 1);
            if (!line.isBlank()) {
                jsonBuilder.append(line).append('\n');
            }
        }

        if (jsonBuilder.isEmpty()) {
            return List.of();
        }

        JsonNode root = objectMapper.readTree(jsonBuilder.toString());
        JsonNode cases = root.get("cases");
        if (cases == null || !cases.isArray()) {
            return List.of();
        }

        List<BenchmarkTestCase> testCases = new ArrayList<>();
        for (JsonNode node : cases) {
            testCases.add(new BenchmarkTestCase(
                    node.path("id").asInt(),
                    node.path("category").asText(""),
                    node.path("question").asText(""),
                    node.path("expected_answer").asText(""),
                    node.path("source_pages").asText(""),
                    node.path("vector_index").asText(""),
                    node.path("difficulty").asText(""),
                    node.path("expected_behavior").asText("answer_with_source")
            ));
        }
        return testCases;
    }

    private List<BenchmarkTestCase> parseTestSheet(Sheet sheet) {
        List<BenchmarkTestCase> testCases = new ArrayList<>();

        for (int rowIndex = 3; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }

            String question = readCell(row, 2);
            if (question.isBlank()) {
                continue;
            }

            int id = parseInt(readCell(row, 0), rowIndex - 2);
            testCases.add(new BenchmarkTestCase(
                    id,
                    readCell(row, 1),
                    question,
                    readCell(row, 3),
                    readCell(row, 4),
                    readCell(row, 5),
                    readCell(row, 6),
                    "answer_with_source"
            ));
        }

        return testCases;
    }

    private String readCell(Row row, int columnIndex) {
        Cell cell = row.getCell(columnIndex);
        if (cell == null) {
            return "";
        }
        return DATA_FORMATTER.formatCellValue(cell).trim();
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }
}
