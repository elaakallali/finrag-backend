package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentChunkDto;

import java.util.List;

public interface IDynamicChunkingService {

    List<DocumentChunkDto> chunk(String markdown, String sourceName, String strategyName);
}
