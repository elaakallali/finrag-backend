package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentChunkDto;

import java.util.List;

public interface IDynamicChunkingFactory {

    List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName);

    List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName, Integer maxTokens, Integer overlapTokens);
}
