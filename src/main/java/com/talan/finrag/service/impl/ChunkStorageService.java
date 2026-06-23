package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkDto;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkStorageService implements IChunkStorageService {

    private final VectorStore vectorStore;

    @Override
    public List<ChunkDto> store(List<Chunk> chunks, String document) {
        log.info("Stockage de {} chunks pour {}", chunks.size(), document);

        List<ChunkDto> results = new ArrayList<>();
        List<Document> documents = new ArrayList<>();
        int total = chunks.size();

        for (Chunk chunk : chunks) {
            documents.add(new Document(chunk.content(), Map.of(
                    "chunk", chunk.id(),
                    "total", total,
                    "source", document
            )));

            results.add(new ChunkDto(
                    String.format("chunk_%04d", chunk.id()),
                    chunk.title(),
                    chunk.id(),
                    chunk.content().length(),
                    chunk.content()
            ));
        }

        vectorStore.add(documents);

        log.info("{} chunks stockés pour {}", results.size(), document);
        return results;
    }
}
