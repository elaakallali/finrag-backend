package com.talan.finrag.controller;

import com.talan.finrag.dto.EmbeddingResponseDto;
import com.talan.finrag.service.IEmbeddingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/embedding")
@RequiredArgsConstructor
public class EmbeddingController {

    private final IEmbeddingService embeddingService;

    @PostMapping
    public EmbeddingResponseDto embed(@RequestBody String text) {
        return new EmbeddingResponseDto(embeddingService.embed(text));
    }
}
