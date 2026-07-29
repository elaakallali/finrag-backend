package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.QueryResponseDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.dto.SourceDto;
import com.talan.finrag.service.IPromptBuilderService;
import com.talan.finrag.service.IReportQueryService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportQueryService implements IReportQueryService {

    // 5 était trop restrictif : les totaux de bilan (ex. "TOTAL ACTIF") sont parfois isolés dans
    // un chunk de score légèrement plus faible que le détail du tableau (vérifié empiriquement en
    // position ~8 sur une question de bilan réelle) et se retrouvaient donc hors contexte du LLM.
    private static final int DEFAULT_TOP_K = 10;
    private static final int EXCERPT_MAX_LENGTH = 400;
    private static final String NO_RESULTS_MESSAGE =
            "Aucune information pertinente n'a été trouvée dans les rapports ou textes réglementaires indexés pour cette question.";

    private final ISimilaritySearchService similaritySearchService;
    private final IPromptBuilderService promptBuilderService;
    private final ChatModel chatModel;

    @Override
    public QueryResponseDto ask(String question, Integer topK) {
        int effectiveTopK = topK != null && topK > 0 ? topK : DEFAULT_TOP_K;

        MultiStoreSearchResult results = similaritySearchService.searchAll(question, effectiveTopK);
        String answer = generateAnswer(question, results);
        List<SourceDto> sources = results.allResults().stream().map(this::toSource).toList();

        return new QueryResponseDto(answer, sources);
    }

    private String generateAnswer(String question, MultiStoreSearchResult results) {
        if (results.allResults().isEmpty()) {
            return NO_RESULTS_MESSAGE;
        }

        Prompt prompt = promptBuilderService.buildPrompt(question, results.reportResults(), results.regulationResults());
        log.debug("Prompt LLM assemblé :\n{}", prompt.getContents());

        try {
            ChatResponse response = chatModel.call(prompt);
            String generated = response.getResult().getOutput().getText();
            return generated != null && !generated.isBlank() ? generated.trim() : buildExtractiveAnswer(results.allResults());
        } catch (Exception e) {
            log.warn("Échec de l'appel au LLM, retour à la réponse extractive : {}", e.getMessage());
            return buildExtractiveAnswer(results.allResults());
        }
    }

    private String buildExtractiveAnswer(List<SearchResultDto> results) {
        StringBuilder answer = new StringBuilder(
                "Voici les extraits les plus pertinents trouvés dans les rapports indexés :\n\n"
        );

        for (int i = 0; i < results.size(); i++) {
            answer.append(i + 1).append(". ").append(truncate(results.get(i).content())).append("\n\n");
        }

        return answer.toString().trim();
    }

    private String truncate(String content) {
        String normalized = content == null ? "" : content.trim();
        if (normalized.length() <= EXCERPT_MAX_LENGTH) {
            return normalized;
        }
        return normalized.substring(0, EXCERPT_MAX_LENGTH).trim() + "…";
    }

    private SourceDto toSource(SearchResultDto result) {
        Object fileName = result.metadata().get("filename");
        Object page = result.metadata().get("page");

        return new SourceDto(
                fileName != null ? fileName.toString() : "inconnu",
                page instanceof Number pageNumber ? pageNumber.intValue() : null,
                result.score()
        );
    }
}