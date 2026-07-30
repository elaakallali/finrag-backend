package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.RagQueryResponseDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.dto.SourceDto;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.IPromptBuilder;
import com.talan.finrag.service.IRagQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RagQueryService implements IRagQueryService {

    private static final int TOP_K = 5;

    private final IMultiStoreSearchService multiStoreSearchService;
    private final IPromptBuilder promptBuilder;
    private final ChatClient.Builder chatClientBuilder;

    @Override
    public RagQueryResponseDto ask(String question) {
        return askInternal(question, multiStoreSearchService.searchAll(question, TOP_K));
    }

    @Override
    public RagQueryResponseDto ask(String question, UUID conversationId) {
        List<SearchResultDto> chunks = multiStoreSearchService.searchForConversation(
                question, TOP_K, conversationId
        );
        return askInternal(question, chunks);
    }

    @Override
    public Flux<ChatStreamEvent> askStream(String question, UUID conversationId) {
        return Mono.fromCallable(() -> prepareStream(question, conversationId))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(this::streamFromPrep);
    }

    private RagQueryResponseDto askInternal(String question, List<SearchResultDto> chunks) {
        List<SourceDto> sources = chunks.stream().map(this::toSource).toList();
        String prompt = promptBuilder.build(question, chunks);

        if (chunks.isEmpty()) {
            return new RagQueryResponseDto(
                    "Je n'ai trouve aucune information pertinente dans les documents indexes.",
                    sources,
                    prompt
            );
        }

        String answer = callLlm(prompt, chunks);
        return new RagQueryResponseDto(answer, sources, prompt);
    }

    private StreamPrep prepareStream(String question, UUID conversationId) {
        List<SearchResultDto> chunks = multiStoreSearchService.searchForConversation(
                question, TOP_K, conversationId
        );
        List<SourceDto> sources = chunks.stream().map(this::toSource).toList();
        String prompt = promptBuilder.build(question, chunks);
        return new StreamPrep(chunks, sources, prompt);
    }

    private Flux<ChatStreamEvent> streamFromPrep(StreamPrep prep) {
        Flux<ChatStreamEvent> sourcesEvent = Flux.just(ChatStreamEvent.sources(prep.sources()));

        if (prep.chunks().isEmpty()) {
            return Flux.concat(
                    sourcesEvent,
                    Flux.just(ChatStreamEvent.token(
                            "Je n'ai trouve aucune information pertinente dans les documents indexes."
                    ))
            );
        }

        Flux<ChatStreamEvent> tokens = streamLlm(prep.prompt())
                .map(ChatStreamEvent::token)
                .onErrorResume(error -> {
                    log.warn("LLM stream indisponible, reponse de secours", error);
                    return Flux.just(ChatStreamEvent.token(fallbackExcerpt(prep.chunks())));
                });

        // sources d'abord, puis tokens un par un (done = ConversationService apres save)
        return Flux.concat(sourcesEvent, tokens);
    }

    private Flux<String> streamLlm(String prompt) {
        return chatClientBuilder.build()
                .prompt()
                .user(prompt)
                .stream()
                .content()
                .filter(token -> token != null && !token.isEmpty());
    }

    private String callLlm(String prompt, List<SearchResultDto> chunks) {
        try {
            return chatClientBuilder.build()
                    .prompt()
                    .user(prompt)
                    .call()
                    .content();
        } catch (Exception e) {
            log.warn("LLM indisponible, reponse de secours", e);
            return fallbackExcerpt(chunks);
        }
    }

    private String fallbackExcerpt(List<SearchResultDto> chunks) {
        String excerpt = chunks.get(0).content();
        if (excerpt.length() > 700) {
            excerpt = excerpt.substring(0, 700) + "...";
        }
        return "Le modele de langage n'est pas disponible. Extrait le plus pertinent :\n\n" + excerpt;
    }

    private SourceDto toSource(SearchResultDto result) {
        Map<String, Object> metadata = result.metadata() != null ? result.metadata() : Map.of();
        String filename = stringValue(metadata.get("filename"), stringValue(metadata.get("source"), "Document inconnu"));
        return new SourceDto(
                filename,
                extractSection(result.content()),
                result.score(),
                result.store()
        );
    }

    private String extractSection(String content) {
        if (content == null || content.isBlank()) {
            return "—";
        }
        String firstLine = content.lines().findFirst().orElse("").replace("##", "").trim();
        return firstLine.isBlank() ? "—" : firstLine;
    }

    private String stringValue(Object value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String text = value.toString().trim();
        return text.isBlank() ? fallback : text;
    }

    private record StreamPrep(
            List<SearchResultDto> chunks,
            List<SourceDto> sources,
            String prompt
    ) {}
}
