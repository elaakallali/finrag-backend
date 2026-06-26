package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;

import java.util.List;

public interface IChunkStorageService {

    List<Chunk> store(List<Chunk> chunks, String document, DocumentType documentType, String chunkConfig);
}
