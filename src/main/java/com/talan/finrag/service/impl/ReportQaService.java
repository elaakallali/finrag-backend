package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.ReportAnswerSourceDto;
import com.talan.finrag.dto.MultiStoreSearchResultDto;
import com.talan.finrag.dto.SearchAnswerStreamEventDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import com.talan.finrag.service.IReportQaService;
import com.talan.finrag.service.IMultiStoreSearchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
public class ReportQaService implements IReportQaService {

    private static final int PROMPT_CONTENT_LIMIT = 500;
    private static final int MAX_QA_SOURCES = 5;
    private static final int MIN_RETRIEVAL_TOP_K = 8;
    private static final int RETRIEVAL_MULTIPLIER = 2;
    private static final int LLM_TIMEOUT_SECONDS = 180;
    private final IMultiStoreSearchService multiStoreSearchService;
    @Nullable
    private final ChatClient chatClient;
    private final ExecutorService llmExecutor = Executors.newSingleThreadExecutor();

    public ReportQaService(
            IMultiStoreSearchService multiStoreSearchService,
            ObjectProvider<ChatModel> chatModelProvider
    ) {
        this.multiStoreSearchService = multiStoreSearchService;
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        this.chatClient = chatModel == null ? null : ChatClient.create(chatModel);
    }

    @Override
    public ReportAnswerResponseDto askReport(String query, int topK) {
        return askReport(query, topK, List.of());
    }

    @Override
    public ReportAnswerResponseDto askReport(String query, int topK, List<SearchHistoryItemDto> conversationHistory) {
        long startedAt = System.currentTimeMillis();
        int effectiveTopK = limitTopK(topK);
        String retrievalQuery = buildRetrievalQuery(query, conversationHistory);

        List<MultiStoreSearchResultDto> rawSources = multiStoreSearchService.search(
                retrievalQuery,
                Math.max(effectiveTopK * RETRIEVAL_MULTIPLIER, MIN_RETRIEVAL_TOP_K)
        );
        long retrievalDurationMs = System.currentTimeMillis() - startedAt;

        List<MultiStoreSearchResultDto> sources = selectQaSources(rawSources, effectiveTopK);

        if (sources.isEmpty()) {
            log.info("Report QA finished without sources in {} ms", System.currentTimeMillis() - startedAt);
            return new ReportAnswerResponseDto(
                    "I could not find relevant indexed sources for this question.",
                    List.of()
            );
        }

        String prompt = buildPrompt(query, sources, conversationHistory);
        long generationStartedAt = System.currentTimeMillis();
        String answer = generateAnswerWithFallback(query, prompt, sources);
        long generationDurationMs = System.currentTimeMillis() - generationStartedAt;

        log.info(
                "Report QA completed in {} ms (retrieval={} ms, generation={} ms, sources={})",
                System.currentTimeMillis() - startedAt,
                retrievalDurationMs,
                generationDurationMs,
                sources.size()
        );

        return new ReportAnswerResponseDto(
                sanitizeAnswer(answer),
                sources.stream()
                        .map(this::toSourceDto)
                        .toList()
        );
    }

    @Override
    public Flux<SearchAnswerStreamEventDto> streamAskReport(String query, int topK) {
        return streamAskReport(query, topK, List.of());
    }

    @Override
    public Flux<SearchAnswerStreamEventDto> streamAskReport(String query, int topK, List<SearchHistoryItemDto> conversationHistory) {
        return Flux.create(emitter -> CompletableFuture.runAsync(() -> {
            long startedAt = System.currentTimeMillis();
            int effectiveTopK = limitTopK(topK);
            String retrievalQuery = buildRetrievalQuery(query, conversationHistory);

            try {
                emitter.next(new SearchAnswerStreamEventDto(
                        "status",
                        "Searching indexed chunks in reports and regulations...",
                        null,
                        null
                ));

                List<MultiStoreSearchResultDto> rawSources = multiStoreSearchService.search(
                        retrievalQuery,
                        Math.max(effectiveTopK * RETRIEVAL_MULTIPLIER, MIN_RETRIEVAL_TOP_K)
                );
                List<MultiStoreSearchResultDto> sources = selectQaSources(rawSources, effectiveTopK);

                if (sources.isEmpty()) {
                    ReportAnswerResponseDto emptyResponse = new ReportAnswerResponseDto(
                            "I could not find relevant indexed sources for this question.",
                            List.of()
                    );
                    emitter.next(new SearchAnswerStreamEventDto("complete", null, null, emptyResponse));
                    emitter.complete();
                    return;
                }

                ReportAnswerResponseDto sourcesOnlyResponse = new ReportAnswerResponseDto(
                        "",
                        sources.stream().map(this::toSourceDto).toList()
                );
                emitter.next(new SearchAnswerStreamEventDto(
                        "sources",
                        "Retrieved supporting sources. Generating the answer...",
                        null,
                        sourcesOnlyResponse
                ));

                String prompt = buildPrompt(query, sources, conversationHistory);
                String answer = sanitizeAnswer(generateAnswerWithFallback(query, prompt, sources));

                emitter.next(new SearchAnswerStreamEventDto(
                        "status",
                        "Streaming the generated answer...",
                        null,
                        null
                ));

                for (String chunk : splitAnswerIntoChunks(answer)) {
                    emitter.next(new SearchAnswerStreamEventDto("answer_chunk", null, chunk, null));
                }

                ReportAnswerResponseDto finalResponse = new ReportAnswerResponseDto(
                        answer,
                        sources.stream().map(this::toSourceDto).toList()
                );

                log.info(
                        "Report QA SSE completed in {} ms (sources={})",
                        System.currentTimeMillis() - startedAt,
                        sources.size()
                );
                emitter.next(new SearchAnswerStreamEventDto("complete", null, null, finalResponse));
                emitter.complete();
            }
            catch (Exception exception) {
                log.warn("Report QA SSE failed for query '{}'", query, exception);
                emitter.next(new SearchAnswerStreamEventDto(
                        "error",
                        "The streamed answer failed. Falling back to the standard response is recommended.",
                        null,
                        null
                ));
                emitter.complete();
            }
        }));
    }

    private int limitTopK(int topK) {
        return Math.max(1, Math.min(topK, MAX_QA_SOURCES));
    }

    private String generateAnswerWithFallback(String query, String prompt, List<MultiStoreSearchResultDto> sources) {
        if (chatClient == null) {
            log.warn("No ChatModel bean is available, using fallback for query '{}'", query);
            return buildFallbackAnswer(query, sources);
        }

        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content(), llmExecutor);

            String answer = future.get(LLM_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (answer != null && !answer.isBlank()) {
                return answer;
            }

            log.warn("LLM returned an empty answer for query '{}', using fallback", query);
        }
        catch (TimeoutException exception) {
            log.warn("LLM generation timed out after {} seconds for query '{}', using fallback",
                    LLM_TIMEOUT_SECONDS, query);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("LLM generation was interrupted for query '{}', using fallback", query, exception);
        }
        catch (ExecutionException exception) {
            log.warn("LLM generation failed for query '{}', using fallback", query, exception.getCause());
        }
        catch (Exception exception) {
            log.warn("LLM generation failed for query '{}', using fallback", query, exception);
        }

        return buildFallbackAnswer(query, sources);
    }

    private String buildFallbackAnswer(String query, List<MultiStoreSearchResultDto> sources) {
        MultiStoreSearchResultDto topSource = sources.get(0);
        String fullPassage = normalizeWhitespace(topSource.content());

        if (fullPassage.isBlank()) {
            return "A relevant indexed chunk was found, but no concise answer could be generated.";
        }

        return "I could not generate a precise answer for the question \"" + query + "\". "
                + "The most relevant retrieved passage is: " + fullPassage;
    }

    private String buildPrompt(
            String query,
            List<MultiStoreSearchResultDto> sources,
            List<SearchHistoryItemDto> conversationHistory
    ) {
        StringBuilder context = new StringBuilder();

        for (int i = 0; i < sources.size(); i++) {
            MultiStoreSearchResultDto source = sources.get(i);
            SourceMetadata metadata = extractSourceMetadata(source.metadata());
            context.append("Source ").append(i + 1).append('\n')
                    .append("Store: ").append(source.documentType().getValue()).append('\n')
                    .append("File: ").append(metadata.sourceName()).append('\n')
                    .append("Page start: ").append(metadata.pageStart()).append('\n')
                    .append("Page end: ").append(metadata.pageEnd()).append('\n')
                    .append("Score: ").append(source.score()).append('\n')
                    .append("Content:\n").append(shortenPromptContent(source.content())).append("\n\n");
        }

        String conversationContext = buildConversationContext(conversationHistory);

        return """
                You are a financial and regulatory RAG assistant.
                You are answering inside an ongoing conversation thread.
                Answer the user's question only from the provided context.
                The context can come from fin-reports and fin-regulation.
                If the context is not enough, say that the answer is not available in the indexed documents.
                Keep the answer concise, factual, and under 3 short sentences.
                Answer in the same language as the user's question.
                Do not quote irrelevant passages.
                If the question asks for an amount, return the amount when present.
                If the context states that something is not recognized or not booked, say that clearly.
                Use the recent conversation only to understand follow-up references such as "that", "it", or comparisons.
                Do not invent facts that are not present in the retrieved context.

                Recent conversation:
                %s

                User question:
                %s

                Context:
                %s
                """.formatted(conversationContext, query, context);
    }

    private String buildConversationContext(List<SearchHistoryItemDto> conversationHistory) {
        if (conversationHistory == null || conversationHistory.isEmpty()) {
            return "No previous conversation.";
        }

        List<SearchHistoryItemDto> chronological = conversationHistory.stream()
                .sorted(Comparator.comparing(SearchHistoryItemDto::createdAt))
                .toList();

        return chronological.stream()
                .map(item -> "User: " + sanitizeConversationLine(item.question()) + "\n"
                        + "Assistant: " + sanitizeConversationLine(item.answer()))
                .collect(Collectors.joining("\n\n"));
    }

    private String buildRetrievalQuery(String query, List<SearchHistoryItemDto> conversationHistory) {
        if (query == null || query.isBlank()) {
            return "";
        }

        if (conversationHistory == null || conversationHistory.isEmpty()) {
            return query;
        }

        String trimmed = query.trim();
        long termCount = trimmed.split("\\s+").length;
        boolean shortFollowUp = trimmed.length() <= 60 || termCount <= 8;
        if (!shortFollowUp) {
            return trimmed;
        }

        SearchHistoryItemDto latestTurn = conversationHistory.stream()
                .sorted(Comparator.comparing(SearchHistoryItemDto::createdAt).reversed())
                .findFirst()
                .orElse(null);

        if (latestTurn == null) {
            return trimmed;
        }

        return latestTurn.question() + " " + trimmed;
    }

    private String sanitizeConversationLine(String value) {
        return normalizeWhitespace(value);
    }

    private List<MultiStoreSearchResultDto> selectQaSources(List<MultiStoreSearchResultDto> rawSources, int topK) {
        LinkedHashMap<String, MultiStoreSearchResultDto> uniqueSources = new LinkedHashMap<>();
        List<MultiStoreSearchResultDto> rankedSources = rawSources.stream()
                .sorted(Comparator
                        .comparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        for (MultiStoreSearchResultDto source : rankedSources) {
            uniqueSources.putIfAbsent(buildSourceKey(source), source);
            if (uniqueSources.size() >= topK) {
                break;
            }
        }

        return uniqueSources.values().stream()
                .limit(topK)
                .toList();
    }

    private String buildSourceKey(MultiStoreSearchResultDto source) {
        SourceMetadata metadata = extractSourceMetadata(source.metadata());
        return "%s|%s|%s|%s|%s".formatted(
                source.documentType(),
                metadata.sourceName(),
                metadata.pageStart(),
                metadata.pageEnd(),
                normalizeWhitespace(source.content())
        );
    }

    private ReportAnswerSourceDto toSourceDto(MultiStoreSearchResultDto source) {
        SourceMetadata metadata = extractSourceMetadata(source.metadata());
        return new ReportAnswerSourceDto(
                source.documentType(),
                metadata.sourceName(),
                metadata.pageStart(),
                metadata.pageEnd(),
                source.score(),
                normalizeWhitespace(source.content())
        );
    }

    private String shortenPromptContent(String content) {
        if (content == null) {
            return "";
        }

        String normalized = normalizeWhitespace(content);
        if (normalized.length() <= PROMPT_CONTENT_LIMIT) {
            return normalized;
        }

        return normalized.substring(0, PROMPT_CONTENT_LIMIT) + "...";
    }

    private String normalizeWhitespace(String content) {
        if (content == null) {
            return "";
        }

        return content.replace("\r", " ")
                .replace("\n", " ")
                .trim();
    }

    private String sanitizeAnswer(String answer) {
        if (answer == null || answer.isBlank()) {
            return "No answer was generated.";
        }
        return answer.trim();
    }

    private List<String> splitAnswerIntoChunks(String answer) {
        if (answer == null || answer.isBlank()) {
            return List.of("No answer was generated.");
        }

        int chunkSize = 120;
        LinkedHashMap<Integer, String> chunks = new LinkedHashMap<>();
        for (int index = 0; index < answer.length(); index += chunkSize) {
            int end = Math.min(answer.length(), index + chunkSize);
            chunks.put(index, answer.substring(index, end));
        }

        return List.copyOf(chunks.values());
    }

    private String readString(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private String readSourceName(Map<String, Object> metadata) {
        String sourceName = readString(metadata, "sourceName");
        if (sourceName != null && !sourceName.isBlank()) {
            return sourceName;
        }

        String source = readString(metadata, "source");
        if (source != null && !source.isBlank()) {
            return source;
        }

        return readString(metadata, "filename");
    }

    private Integer readInteger(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }

        Object value = metadata.get(key);
        return parseIntegerValue(value, key);
    }

    private Integer parseIntegerValue(Object value, String key) {
        if (value == null) {
            return null;
        }

        if (value instanceof Number number) {
            return number.intValue();
        }

        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException exception) {
            log.debug("Unable to parse '{}' metadata value '{}' as integer", key, value);
            return null;
        }
    }

    private SourceMetadata extractSourceMetadata(Map<String, Object> metadata) {
        return new SourceMetadata(
                readSourceName(metadata),
                readInteger(metadata, "pageStart"),
                readInteger(metadata, "pageEnd")
        );
    }

    private record SourceMetadata(
            String sourceName,
            Integer pageStart,
            Integer pageEnd
    ) {
    }

}
