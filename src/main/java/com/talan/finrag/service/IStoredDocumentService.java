package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.StoredDocumentInfo;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface IStoredDocumentService {

    StoredDocumentInfo store(MultipartFile file, DocumentType documentType) throws IOException;

    Resource loadAsResource(String storedFilePath);

    void deleteQuietly(String storedFilePath);
}
