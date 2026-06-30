package com.talan.finrag.service.impl;

import com.talan.finrag.dto.BenchmarkCombinationResult;
import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.dto.QuestionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Évalue une combinaison (méthode, taille, overlap) déjà indexée en recherchant,
 * pour chaque question du jeu de test, si le chiffre clé de la réponse attendue
 * apparaît dans le top-K récupéré. Métrique proxy de pertinence retrieval-only
 * (pas d'appel LLM) — pensée pour être remplacée/complétée plus tard par une
 * évaluation basée sur la réponse générée.
 */
@Slf4j
@Component
public class BenchmarkScoringService {

    private static final Pattern DIGIT_GROUP = Pattern.compile("[\\d][\\d\\s]{3,}\\d");

    public BenchmarkCombinationResult evaluate(
            VectorStore vectorStore,
            String runId,
            String strategy,
            int chunkSizeTokens,
            double overlapRatio,
            int topK,
            List<FinancialTestCase> testCases,
            int chunkCount,
            long chunkingDurationMs,
            long indexingDurationMs
    ) {
        String filterExpression = String.format(
                "runId == '%s' && strategy == '%s' && chunkSizeTokens == %d",
                runId, strategy, chunkSizeTokens
        );

        List<QuestionResult> questionResults = new ArrayList<>();
        Map<String, List<Boolean>> hitsByCategory = new LinkedHashMap<>();

        for (FinancialTestCase testCase : testCases) {
            if ("out_of_scope".equals(testCase.expectedBehavior())) {
                continue;
            }

            SearchRequest request = SearchRequest.builder()
                    .query(testCase.question())
                    .topK(topK)
                    .filterExpression(filterExpression)
                    .build();

            List<Document> hits = vectorStore.similaritySearch(request);
            QuestionResult result = scoreQuestion(testCase, hits);

            questionResults.add(result);
            hitsByCategory.computeIfAbsent(testCase.category(), key -> new ArrayList<>()).add(result.hit());
        }

        int hitCount = (int) questionResults.stream().filter(QuestionResult::hit).count();
        double hitRate = questionResults.isEmpty() ? 0.0 : (double) hitCount / questionResults.size();

        Map<String, Double> hitRateByCategory = hitsByCategory.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> entry.getValue().stream().mapToDouble(hit -> hit ? 1.0 : 0.0).average().orElse(0.0),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));

        return new BenchmarkCombinationResult(
                strategy, chunkSizeTokens, overlapRatio, chunkCount, chunkingDurationMs, indexingDurationMs,
                questionResults.size(), hitCount, hitRate, hitRateByCategory, questionResults
        );
    }

    private QuestionResult scoreQuestion(FinancialTestCase testCase, List<Document> hits) {
        List<String> expectedDigitTokens = extractDigitTokens(testCase.expectedAnswer());

        int rank = -1;
        for (int i = 0; i < hits.size(); i++) {
            String normalizedContent = digitsOnly(hits.get(i).getText());
            if (expectedDigitTokens.stream().anyMatch(normalizedContent::contains)) {
                rank = i + 1;
                break;
            }
        }

        double topScore = hits.isEmpty() || hits.get(0).getScore() == null ? 0.0 : hits.get(0).getScore();
        return new QuestionResult(testCase.id(), testCase.category(), rank > 0, rank, topScore);
    }

    private List<String> extractDigitTokens(String expectedAnswer) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = DIGIT_GROUP.matcher(expectedAnswer);
        while (matcher.find()) {
            tokens.add(digitsOnly(matcher.group()));
        }
        return tokens;
    }

    private String digitsOnly(String text) {
        return text == null ? "" : text.replaceAll("[^0-9]", "");
    }
}
