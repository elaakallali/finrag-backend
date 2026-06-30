package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.enums.ChunkingStrategyType;
import com.talan.finrag.service.IDynamicChunkingFactory;
import com.talan.finrag.service.IChunkingStrategy;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DynamicChunkingFactory implements IDynamicChunkingFactory {

    private final List<IChunkingStrategy> strategyList;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;

    @Override
    public List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName) {
        return chunk(markdown, sourceName, strategyName, null, null);
    }

    @Override
    public List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName, Integer maxTokens, Integer overlapTokens) {
        ChunkingStrategyType chunkingStrategyType = ChunkingStrategyType.fromValue(
                strategyName == null || strategyName.isBlank() ? "markdown" : strategyName
        );

        IChunkingStrategy strategy = getStrategies().get(chunkingStrategyType.getValue());
        if (strategy == null) {
            throw new IllegalArgumentException("Chunking strategy not available: " + chunkingStrategyType.getValue());
        }

        List<DocumentChunkDto> chunks = strategy.chunk(markdown, sourceName);
        return tokenChunkingAdjuster.apply(chunks, maxTokens, overlapTokens);
    }

    private Map<String, IChunkingStrategy> getStrategies() {
        return strategyList.stream()
                .collect(Collectors.toMap(IChunkingStrategy::getStrategyName, Function.identity()));
    }
}
