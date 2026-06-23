package com.talan.finrag.service;

import com.talan.finrag.model.Chunk;

import java.util.List;

public interface IChunkingService {

    List<Chunk> chunk(String markdown);
}
