package com.talan.finrag.service.impl;

import com.talan.finrag.service.IChunkingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ChunkingStrategyFactory {

    @Autowired
    private List<IChunkingService> strategies;

    public IChunkingService getStrategy(String strategyName) {
        return strategies.stream()
                .filter(strategy -> strategy.getStrategyName().equalsIgnoreCase(strategyName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown strategy : " + strategyName));
    }

    public List<String> getAllStrategyNames() {
        return strategies.stream()
                .map(IChunkingService::getStrategyName)
                .sorted()
                .toList();
    }
}
