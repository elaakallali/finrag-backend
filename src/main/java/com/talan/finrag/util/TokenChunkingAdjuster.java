package com.talan.finrag.util;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.model.Chunk;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TokenChunkingAdjuster {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\S+");

    public List<DocumentChunkDto> apply(List<DocumentChunkDto> chunks, Integer maxTokens, Integer overlapTokens) {
        if (chunks == null || chunks.isEmpty() || maxTokens == null || maxTokens <= 0) {
            return chunks;
        }

        int safeOverlap = overlapTokens == null ? 0 : Math.max(0, overlapTokens);
        List<DocumentChunkDto> adjusted = new ArrayList<>();

        for (DocumentChunkDto chunk : chunks) {
            adjusted.addAll(splitChunk(chunk, maxTokens, safeOverlap));
        }

        return adjusted;
    }

    public List<Chunk> applyClassic(List<Chunk> chunks, Integer maxTokens, Integer overlapTokens) {
        if (chunks == null || chunks.isEmpty() || maxTokens == null || maxTokens <= 0) {
            return chunks;
        }

        int safeOverlap = overlapTokens == null ? 0 : Math.max(0, overlapTokens);
        List<Chunk> adjusted = new ArrayList<>();
        int nextId = 0;

        for (Chunk chunk : chunks) {
            adjusted.addAll(splitClassicChunk(chunk, maxTokens, safeOverlap, nextId));
            nextId = adjusted.size();
        }

        return adjusted;
    }

    private List<DocumentChunkDto> splitChunk(DocumentChunkDto chunk, int maxTokens, int overlapTokens) {
        String content = chunk.getContent();
        if (content == null || content.isBlank()) {
            return List.of(chunk);
        }

        List<TokenSpan> tokens = extractTokens(content);
        if (tokens.size() <= maxTokens) {
            return List.of(chunk);
        }

        int effectiveOverlap = Math.min(overlapTokens, Math.max(0, maxTokens - 1));
        List<DocumentChunkDto> parts = new ArrayList<>();

        int startTokenIndex = 0;
        int partIndex = 1;

        while (startTokenIndex < tokens.size()) {
            int endTokenIndex = Math.min(startTokenIndex + maxTokens, tokens.size());

            int startChar = tokens.get(startTokenIndex).start();
            int endChar = tokens.get(endTokenIndex - 1).end();
            String partContent = content.substring(startChar, endChar).trim();

            parts.add(DocumentChunkDto.builder()
                    .chunkId(chunk.getChunkId() + "-t" + partIndex)
                    .sourceName(chunk.getSourceName())
                    .sectionTitle(chunk.getSectionTitle())
                    .chunkType(chunk.getChunkType())
                    .pageStart(chunk.getPageStart())
                    .pageEnd(chunk.getPageEnd())
                    .content(partContent)
                    .build());

            if (endTokenIndex >= tokens.size()) {
                break;
            }

            int nextStart = endTokenIndex - effectiveOverlap;
            if (nextStart <= startTokenIndex) {
                nextStart = endTokenIndex;
            }

            startTokenIndex = nextStart;
            partIndex++;
        }

        return parts;
    }

    private List<TokenSpan> extractTokens(String content) {
        List<TokenSpan> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(content);
        while (matcher.find()) {
            tokens.add(new TokenSpan(matcher.start(), matcher.end()));
        }
        return tokens;
    }

    private List<Chunk> splitClassicChunk(Chunk chunk, int maxTokens, int overlapTokens, int idOffset) {
        String content = chunk.content();
        if (content == null || content.isBlank()) {
            return List.of(chunk);
        }

        List<TokenSpan> tokens = extractTokens(content);
        if (tokens.size() <= maxTokens) {
            return List.of(new Chunk(idOffset, chunk.title(), chunk.content()));
        }

        int effectiveOverlap = Math.min(overlapTokens, Math.max(0, maxTokens - 1));
        List<Chunk> parts = new ArrayList<>();
        int startTokenIndex = 0;
        int partIndex = 1;

        while (startTokenIndex < tokens.size()) {
            int endTokenIndex = Math.min(startTokenIndex + maxTokens, tokens.size());
            int startChar = tokens.get(startTokenIndex).start();
            int endChar = tokens.get(endTokenIndex - 1).end();
            String partContent = content.substring(startChar, endChar).trim();

            parts.add(new Chunk(
                    idOffset + parts.size(),
                    chunk.title() + " (part " + partIndex + ")",
                    partContent
            ));

            if (endTokenIndex >= tokens.size()) {
                break;
            }

            int nextStart = endTokenIndex - effectiveOverlap;
            if (nextStart <= startTokenIndex) {
                nextStart = endTokenIndex;
            }

            startTokenIndex = nextStart;
            partIndex++;
        }

        return parts;
    }

    private record TokenSpan(int start, int end) {
    }
}
