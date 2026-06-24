package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentChunkDto;

import java.util.List;

public interface IChunkingStrategy {

    List<DocumentChunkDto> chunk(String content, String sourceName);

    String getStrategyName();
}
