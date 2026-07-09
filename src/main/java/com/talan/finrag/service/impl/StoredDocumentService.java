package com.talan.finrag.service.impl;

import com.talan.finrag.config.StorageProperties;
import com.talan.finrag.service.IStoredDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StoredDocumentService implements IStoredDocumentService {

    private final StorageProperties storageProperties;

    @Override
    public Path save(MultipartFile file, UUID ingestionId) {
        try {
            Path uploadDir = Path.of(storageProperties.uploadDir());
            Files.createDirectories(uploadDir);

            String extension = resolveExtension(file.getOriginalFilename());
            Path target = uploadDir.resolve(ingestionId + extension);
            file.transferTo(target);
            return target;
        } catch (IOException e) {
            throw new IllegalStateException("Unable to store uploaded document", e);
        }
    }

    @Override
    public Resource load(UUID ingestionId) {
        Path file = resolveStoredFile(ingestionId);
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("Stored document not found for id: " + ingestionId);
        }
        return new FileSystemResource(file);
    }

    @Override
    public boolean exists(UUID ingestionId) {
        return Files.exists(resolveStoredFile(ingestionId));
    }

    private Path resolveStoredFile(UUID ingestionId) {
        Path uploadDir = Path.of(storageProperties.uploadDir());
        Path pdf = uploadDir.resolve(ingestionId + ".pdf");
        if (Files.exists(pdf)) {
            return pdf;
        }
        return uploadDir.resolve(ingestionId.toString());
    }

    private String resolveExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return ".pdf";
        }
        return filename.substring(filename.lastIndexOf('.'));
    }
}
