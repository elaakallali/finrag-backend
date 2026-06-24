package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.enums.ChunkingStrategyType;
import com.talan.finrag.service.IDynamicChunkingService;
import com.talan.finrag.service.IChunkingStrategy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DynamicChunkingService implements IDynamicChunkingService {

    private final List<IChunkingStrategy> strategyList;

    @Override
    public List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName) {
        ChunkingStrategyType chunkingStrategyType = ChunkingStrategyType.fromValue(
                strategyName == null || strategyName.isBlank() ? "markdown" : strategyName
        );

        Map<String, IChunkingStrategy> strategies = strategyList.stream()
                .collect(Collectors.toMap(IChunkingStrategy::getStrategyName, Function.identity()));

        IChunkingStrategy strategy = strategies.get(chunkingStrategyType.getValue());
        if (strategy == null) {
            throw new IllegalArgumentException("Chunking strategy not available: " + chunkingStrategyType.getValue());
        }

        return strategy.chunk(markdown, sourceName);
    }
}
