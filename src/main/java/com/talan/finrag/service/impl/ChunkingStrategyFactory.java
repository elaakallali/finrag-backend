package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ChunkingStrategyFactory {

    private final Map<String, IChunkingService> strategies;

    public ChunkingStrategyFactory(
            List<IChunkingService> services
    ) {

        this.strategies =
                services.stream()
                        .collect(Collectors.toMap(
                                IChunkingService::getStrategyName,
                                service -> service
                        ));
    }

    public IChunkingService getStrategy(
            String strategyName
    ) {

        IChunkingService strategy =
                strategies.get(
                        strategyName.toUpperCase()
                );

        if (strategy == null) {

            throw new IllegalArgumentException(
                    "Unknown strategy : "
                            + strategyName
            );
        }

        return strategy;
    }
}
