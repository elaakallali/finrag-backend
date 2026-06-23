package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.service.IDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final IDocumentService documentService;

    @PostMapping("/upload")
    public DocumentUploadResponseDto uploadDocument(@RequestParam("file") MultipartFile file) throws Exception {
        return documentService.upload(file);
    }
}
