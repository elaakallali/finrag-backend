package com.talan.finrag.service;

import java.util.List;

public interface IChunkingService {

    String getStrategyName();

    List<String> chunkDocument(String markdown);
}
