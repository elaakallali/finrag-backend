package com.talan.finrag.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import com.talan.finrag.service.IEmbeddingService;

@Service
@RequiredArgsConstructor
public class EmbeddingService implements IEmbeddingService {

    private final EmbeddingModel embeddingModel;

    @Override
    public float[] embed(String text) {
        return embeddingModel.embed(text);
    }
}