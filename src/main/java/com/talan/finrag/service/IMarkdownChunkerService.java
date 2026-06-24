package com.talan.finrag.service;

import com.talan.finrag.model.Chunk;

import java.util.List;

public interface IMarkdownChunkerService {

    String normalize(String markdown);

    List<Chunk> extractChunks(String normalizedMarkdown);

    List<String> splitByHeading(String markdown);
}
