package com.talan.finrag.service.impl;

import com.talan.finrag.config.StorageProperties;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.StoredDocumentInfo;
import com.talan.finrag.service.IStoredDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class StoredDocumentService implements IStoredDocumentService {

    private final StorageProperties storageProperties;

    @Override
    public StoredDocumentInfo store(MultipartFile file, DocumentType documentType) throws IOException {
        String originalFilename = file.getOriginalFilename();
        String safeFilename = originalFilename != null && !originalFilename.isBlank()
                ? originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_")
                : "document.bin";

        Path directory = Paths.get(storageProperties.uploadDir(), documentType.getValue()).toAbsolutePath().normalize();
        Files.createDirectories(directory);

        Path destination = directory.resolve(UUID.randomUUID() + "-" + safeFilename);
        Files.copy(file.getInputStream(), destination, StandardCopyOption.REPLACE_EXISTING);

        log.info("Stored uploaded file {} at {}", safeFilename, destination);
        return new StoredDocumentInfo(destination, file.getContentType());
    }

    @Override
    public Resource loadAsResource(String storedFilePath) {
        try {
            Path path = Paths.get(storedFilePath).toAbsolutePath().normalize();
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new IllegalArgumentException("Stored file not found: " + storedFilePath);
            }
            return resource;
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Invalid stored file path: " + storedFilePath, e);
        }
    }

    @Override
    public void deleteQuietly(String storedFilePath) {
        if (storedFilePath == null || storedFilePath.isBlank()) {
            return;
        }

        try {
            Files.deleteIfExists(Paths.get(storedFilePath));
            log.info("Deleted stored file {}", storedFilePath);
        } catch (IOException e) {
            log.warn("Unable to delete stored file {}", storedFilePath, e);
        }
    }
}
