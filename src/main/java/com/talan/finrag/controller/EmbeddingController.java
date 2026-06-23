package com.talan.finrag.controller;

import com.talan.finrag.service.impl.EmbeddingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/embedding")
@RequiredArgsConstructor
public class EmbeddingController {

    private final EmbeddingService embeddingService;

    @PostMapping
    public float[] embed(@RequestBody String text) {
        return embeddingService.embed(text);
    }
}
