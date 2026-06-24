package com.talan.finrag.controller;

import com.talan.finrag.service.impl.EmbeddingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/embedding")
@RequiredArgsConstructor
public class EmbeddingController {

    private final EmbeddingService embeddingService;

    @GetMapping("/test")
    public String testEmbedding() {

        float[] vector =
                embeddingService.embed(
                        "Les créances clients"
                );

        return "Dimension = "
                + vector.length;
    }
}