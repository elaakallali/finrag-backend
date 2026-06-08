package com.talan.finrag.controller;

import com.talan.finrag.service.impl.ParsingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final ParsingService parsingService;

    @PostMapping("/upload")
    public String uploadDocument(
            @RequestParam("file") MultipartFile file
    ) throws Exception {

        return parsingService.extractText(file);
    }
}