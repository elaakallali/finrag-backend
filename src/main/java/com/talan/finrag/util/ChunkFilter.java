package com.talan.finrag.util;

import com.talan.finrag.dto.DocumentChunkDto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ChunkFilter {

    private static final int MIN_TEXT_CHARS = 80;

    private final ChunkIdGenerator chunkIdGenerator;

    public ChunkFilter(ChunkIdGenerator chunkIdGenerator) {
        this.chunkIdGenerator = chunkIdGenerator;
    }

    public List<DocumentChunkDto> mergeSmallTextChunks(List<DocumentChunkDto> chunks, String sourceName) {
        List<DocumentChunkDto> merged = new ArrayList<>();
        DocumentChunkDto pending = null;

        for (DocumentChunkDto chunk : chunks) {
            if (!"TEXT".equals(chunk.getChunkType())) {
                if (pending != null) {
                    merged.add(pending);
                    pending = null;
                }
                merged.add(chunk);
                continue;
            }

            if (pending == null) {
                pending = chunk;
                continue;
            }

            boolean shouldMerge =
                    pending.getContent() != null
                            && pending.getContent().length() < MIN_TEXT_CHARS
                            && samePageScope(pending, chunk);

            if (shouldMerge) {
                pending = DocumentChunkDto.builder()
                        .chunkId(chunkIdGenerator.buildChunkId(
                                sourceName,
                                pending.getSectionTitle(),
                                extractTrailingIndex(chunk.getChunkId())
                        ))
                        .sourceName(sourceName)
                        .sectionTitle(pending.getSectionTitle())
                        .chunkType("TEXT")
                        .pageStart(coalescePageStart(pending, chunk))
                        .pageEnd(coalescePageEnd(pending, chunk))
                        .content(pending.getContent() + System.lineSeparator() + System.lineSeparator() + chunk.getContent())
                        .build();
            } else {
                merged.add(pending);
                pending = chunk;
            }
        }

        if (pending != null) {
            merged.add(pending);
        }

        return merged;
    }

    public List<DocumentChunkDto> filterTinyTextChunks(List<DocumentChunkDto> chunks) {
        List<DocumentChunkDto> filtered = new ArrayList<>();

        for (DocumentChunkDto chunk : chunks) {
            if (!"TEXT".equals(chunk.getChunkType())) {
                filtered.add(chunk);
                continue;
            }

            String content = chunk.getContent() == null ? "" : chunk.getContent().trim();
            if (content.length() < MIN_TEXT_CHARS) {
                continue;
            }

            filtered.add(chunk);
        }

        return filtered;
    }

    private boolean samePageScope(DocumentChunkDto left, DocumentChunkDto right) {
        return equalsNullable(left.getPageStart(), right.getPageStart())
                && equalsNullable(left.getPageEnd(), right.getPageEnd());
    }

    private boolean equalsNullable(Integer left, Integer right) {
        return left == null ? right == null : left.equals(right);
    }

    private Integer coalescePageStart(DocumentChunkDto left, DocumentChunkDto right) {
        return left.getPageStart() != null ? left.getPageStart() : right.getPageStart();
    }

    private Integer coalescePageEnd(DocumentChunkDto left, DocumentChunkDto right) {
        return right.getPageEnd() != null ? right.getPageEnd() : left.getPageEnd();
    }

    private int extractTrailingIndex(String chunkId) {
        Matcher matcher = Pattern.compile("(\\d+)$").matcher(chunkId == null ? "" : chunkId);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 1;
    }
}
