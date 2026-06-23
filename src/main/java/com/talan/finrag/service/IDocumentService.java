package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import org.springframework.web.multipart.MultipartFile;

public interface IDocumentService {

    DocumentUploadResponseDto upload(MultipartFile file) throws Exception;
}
