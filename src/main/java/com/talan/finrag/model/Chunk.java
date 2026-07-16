package com.talan.finrag.model;

import java.util.Collections;
import java.util.Map;

public record Chunk(
        int id,
        String title,
        String content,
        Map<String, Object> metadata
) {

    public Chunk(int id, String title, String content) {
        this(id, title, content, Collections.emptyMap());
    }
}
