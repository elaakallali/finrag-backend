package com.talan.finrag.service.impl;

import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.service.IQuestionSetLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

/**
 * Aiguille le chargement du jeu de questions vers le parseur adapté
 * (JSON ou Excel) en fonction de l'extension du fichier reçu depuis Postman.
 */
@Service
@RequiredArgsConstructor
public class QuestionSetLoaderRouter implements IQuestionSetLoader {

    private final JsonQuestionSetLoader jsonQuestionSetLoader;
    private final ExcelQuestionSetLoader excelQuestionSetLoader;

    @Override
    public List<FinancialTestCase> load(MultipartFile questionsFile) throws IOException {
        String filename = questionsFile.getOriginalFilename() == null
                ? ""
                : questionsFile.getOriginalFilename().toLowerCase(Locale.ROOT);

        try (InputStream stream = questionsFile.getInputStream()) {
            if (filename.endsWith(".xlsx") || filename.endsWith(".xls")) {
                return excelQuestionSetLoader.load(stream);
            }
            return jsonQuestionSetLoader.load(stream);
        }
    }
}
