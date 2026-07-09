package com.talan.finrag.service;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.UUID;

public interface IStoredDocumentService {

    Path save(MultipartFile file, UUID ingestionId);

    Resource load(UUID ingestionId);

    boolean exists(UUID ingestionId);
}
