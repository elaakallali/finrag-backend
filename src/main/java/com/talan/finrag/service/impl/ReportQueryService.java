package com.talan.finrag.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.dto.SourceDto;
import com.talan.finrag.service.IConversationService;
import com.talan.finrag.service.IPromptBuilderService;
import com.talan.finrag.service.IReportQueryService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportQueryService implements IReportQueryService {

    private static final int DEFAULT_TOP_K = 10;
    private static final int EXCERPT_MAX_LENGTH = 400;
    private static final String NO_RESULTS_MESSAGE =
            "Aucune information pertinente n'a été trouvée dans les rapports ou textes réglementaires indexés pour cette question.";

    private final ISimilaritySearchService similaritySearchService;
    private final IPromptBuilderService promptBuilderService;
    private final IConversationService conversationService;
    private final ChatModel chatModel;
    private final ObjectMapper objectMapper;

    @Override
    public Flux<ServerSentEvent<String>> ask(String question, Integer topK, UUID conversationId) {
        int effectiveTopK = topK != null && topK > 0 ? topK : DEFAULT_TOP_K;

        // getHistory(), appendMessage() et searchAll() sont bloquants (JPA, pgvector) : on les exécute
        // sur un pool à part (boundedElastic) pour ne jamais bloquer le thread qui gère le flux réactif.
        return Mono.fromCallable(() -> conversationService.getHistory(conversationId))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(history -> Mono.fromRunnable(() -> conversationService.appendMessage(conversationId, "user", question))
                        .subscribeOn(Schedulers.boundedElastic())
                        // La question est ainsi enregistrée dès réception, avant recherche/streaming :
                        // elle reste préservée même si la génération de la réponse échoue ensuite.
                        .then(Mono.fromCallable(() -> similaritySearchService.searchAll(question, effectiveTopK, conversationId))
                                .subscribeOn(Schedulers.boundedElastic()))
                        .flatMapMany(results -> streamAnswer(question, conversationId, results, history)));
    }

    private Flux<ServerSentEvent<String>> streamAnswer(
            String question, UUID conversationId, MultiStoreSearchResult results, List<ChatMessageDto> history) {
        List<SourceDto> sources = results.allResults().stream().map(this::toSource).toList();

        if (results.allResults().isEmpty()) {
            conversationService.appendMessage(conversationId, "assistant", NO_RESULTS_MESSAGE);
            return Flux.just(tokenEvent(NO_RESULTS_MESSAGE), sourcesEvent(sources));
        }

        Prompt prompt = promptBuilderService.buildPrompt(question, results.reportResults(), results.regulationResults(), history);
        log.debug("Prompt LLM assemblé :\n{}", prompt.getContents());

        StringBuilder fullAnswer = new StringBuilder();

        Flux<ServerSentEvent<String>> tokens = chatModel.stream(prompt)
                .map(response -> response.getResult() != null && response.getResult().getOutput() != null
                        ? response.getResult().getOutput().getText()
                        : null)
                .filter(text -> text != null && !text.isBlank())
                .doOnNext(fullAnswer::append)
                .map(this::tokenEvent)
                .doOnComplete(() -> conversationService.appendMessage(conversationId, "assistant", fullAnswer.toString()))
                .onErrorResume(e -> {
                    log.warn("Échec du streaming LLM, retour à la réponse extractive : {}", e.getMessage());
                    String fallback = buildExtractiveAnswer(results.allResults());
                    conversationService.appendMessage(conversationId, "assistant", fallback);
                    return Flux.just(tokenEvent(fallback));
                });

        return Flux.concat(tokens, Flux.just(sourcesEvent(sources)));
    }

    private ServerSentEvent<String> tokenEvent(String text) {
        return ServerSentEvent.builder(text).event("token").build();
    }

    private ServerSentEvent<String> sourcesEvent(List<SourceDto> sources) {
        try {
            return ServerSentEvent.builder(objectMapper.writeValueAsString(sources)).event("sources").build();
        } catch (JsonProcessingException e) {
            return ServerSentEvent.builder("[]").event("sources").build();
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