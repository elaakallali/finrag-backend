package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResultDto;
import com.talan.finrag.dto.PromptBuildResponseDto;
import com.talan.finrag.dto.PromptContextSourceDto;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.IPromptBuilderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PromptBuilderService implements IPromptBuilderService {

    private static final int EXCERPT_LIMIT = 500;

    private final IMultiStoreSearchService multiStoreSearchService;

    @Override
    public PromptBuildResponseDto buildPrompt(String query, int topK) {
        List<MultiStoreSearchResultDto> results = multiStoreSearchService.search(query, topK);

        StringBuilder context = new StringBuilder();
        for (int i = 0; i < results.size(); i++) {
            MultiStoreSearchResultDto result = results.get(i);
            Map<String, Object> metadata = result.metadata();

            context.append("Source ").append(i + 1).append('\n')
                    .append("Store: ").append(result.documentType().getValue()).append('\n')
                    .append("File: ").append(readSourceName(metadata)).append('\n')
                    .append("Page start: ").append(readInteger(metadata, "pageStart")).append('\n')
                    .append("Page end: ").append(readInteger(metadata, "pageEnd")).append('\n')
                    .append("Score: ").append(result.score()).append('\n')
                    .append("Content:\n").append(shorten(result.content())).append("\n\n");
        }

        String prompt = """
                You are a financial and regulatory RAG assistant.
                Use only the provided context from fin-reports and fin-regulation.
                Combine the relevant accounting and regulatory evidence when answering.
                If the context is insufficient, say that clearly.
                Cite the useful source facts from the retrieved chunks when forming the answer.
                Answer in the same language as the user's question.

                User question:
                %s

                Retrieved context:
                %s
                """.formatted(query, context);

        return new PromptBuildResponseDto(
                query,
                prompt,
                results.stream()
                        .map(this::toSourceDto)
                        .toList()
        );
    }

    private PromptContextSourceDto toSourceDto(MultiStoreSearchResultDto result) {
        Map<String, Object> metadata = result.metadata();
        return new PromptContextSourceDto(
                result.documentType(),
                readSourceName(metadata),
                readInteger(metadata, "pageStart"),
                readInteger(metadata, "pageEnd"),
                result.score(),
                shorten(result.content())
        );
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

    private String readString(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }

        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private Integer readInteger(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }

        Object value = metadata.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }

        try {
            return Integer.parseInt(String.valueOf(value));
        }
        catch (NumberFormatException exception) {
            return null;
        }
    }

    private String shorten(String content) {
        if (content == null) {
            return "";
        }

        String normalized = content.replace("\r", " ")
                .replace("\n", " ")
                .trim();

        if (normalized.length() <= EXCERPT_LIMIT) {
            return normalized;
        }

        return normalized.substring(0, EXCERPT_LIMIT) + "...";
    }
}
