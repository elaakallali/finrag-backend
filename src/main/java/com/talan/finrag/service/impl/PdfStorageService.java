package com.talan.finrag.service.impl;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Slf4j
@Service
public class PdfStorageService {

    private static final Path STORAGE_DIR = Path.of(System.getProperty("user.dir")).resolve("data/regulations");

    @PostConstruct
    void init() throws IOException {
        Files.createDirectories(STORAGE_DIR);
    }

    public String store(MultipartFile file) throws IOException {
        String storedName = UUID.randomUUID() + ".pdf";
        Path target = STORAGE_DIR.resolve(storedName);
        file.transferTo(target);
        return target.toAbsolutePath().toString();
    }

    public void delete(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(Path.of(storedPath));
        } catch (IOException e) {
            log.warn("Impossible de supprimer le fichier PDF {} : {}", storedPath, e.getMessage());
        }
    }
}
