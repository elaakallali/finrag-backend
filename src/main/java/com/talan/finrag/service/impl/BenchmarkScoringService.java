package com.talan.finrag.service.impl;

import com.talan.finrag.dto.BenchmarkCombinationResult;
import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.dto.QuestionResult;
import com.talan.finrag.service.IEmbeddingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Évalue une combinaison (méthode, taille, overlap) déjà indexée en recherchant,
 * pour chaque question du jeu de test, si la réponse attendue apparaît dans le
 * top-K récupéré. Deux modes de comparaison selon la nature de la réponse, choisis
 * dynamiquement (aucune liste de mots prédéfinie) :
 * - réponse numérique (montant, %) -> comparaison des groupes de chiffres
 * - réponse textuelle (oui/non, description) -> similarité cosinus entre l'embedding
 *   de la réponse attendue et l'embedding du chunk (même modèle d'embedding que
 *   celui utilisé pour l'indexation)
 * Métrique proxy de pertinence retrieval-only (pas d'appel LLM) — pensée pour être
 * remplacée/complétée plus tard par une évaluation basée sur la réponse générée.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BenchmarkScoringService {

    private static final Pattern DIGIT_GROUP = Pattern.compile("[\\d][\\d\\s]{3,}\\d");
    private static final double SEMANTIC_MATCH_THRESHOLD = 0.60;

    private final IEmbeddingService embeddingService;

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
        Map<String, float[]> embeddingCache = new HashMap<>();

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
            QuestionResult result = scoreQuestion(testCase, hits, embeddingCache);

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

    private QuestionResult scoreQuestion(FinancialTestCase testCase, List<Document> hits, Map<String, float[]> embeddingCache) {
        List<String> expectedDigitTokens = extractDigitTokens(testCase.expectedAnswer());
        boolean useDigitMatching = !expectedDigitTokens.isEmpty();
        float[] expectedAnswerEmbedding = useDigitMatching
                ? null
                : embeddingCache.computeIfAbsent(testCase.expectedAnswer(), embeddingService::embed);

        int rank = -1;
        for (int i = 0; i < hits.size(); i++) {
            String content = hits.get(i).getText();
            boolean matched = useDigitMatching
                    ? matchesDigits(expectedDigitTokens, content)
                    : matchesSemantically(expectedAnswerEmbedding, content, embeddingCache);
            if (matched) {
                rank = i + 1;
                break;
            }
        }

        double topScore = hits.isEmpty() || hits.get(0).getScore() == null ? 0.0 : hits.get(0).getScore();
        return new QuestionResult(testCase.id(), testCase.category(), rank > 0, rank, topScore);
    }

    private boolean matchesDigits(List<String> expectedDigitTokens, String content) {
        String normalizedContent = digitsOnly(content);
        return expectedDigitTokens.stream().anyMatch(normalizedContent::contains);
    }

    private boolean matchesSemantically(float[] expectedAnswerEmbedding, String content, Map<String, float[]> embeddingCache) {
        float[] contentEmbedding = embeddingCache.computeIfAbsent(content, embeddingService::embed);
        return cosineSimilarity(expectedAnswerEmbedding, contentEmbedding) >= SEMANTIC_MATCH_THRESHOLD;
    }

    private double cosineSimilarity(float[] a, float[] b) {
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dotProduct += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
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
