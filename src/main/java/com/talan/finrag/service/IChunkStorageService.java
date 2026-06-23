package com.talan.finrag.service;

import com.talan.finrag.dto.ChunkDto;
import com.talan.finrag.model.Chunk;

import java.util.List;

public interface IChunkStorageService {

    List<ChunkDto> store(List<Chunk> chunks, String document);
}
