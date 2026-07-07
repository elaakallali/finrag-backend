package com.talan.finrag.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.config.BenchmarkProperties;
import com.talan.finrag.dto.BenchmarkReport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Component
@RequiredArgsConstructor
public class BenchmarkReportExporter {

    private final ObjectMapper objectMapper;
    private final BenchmarkProperties properties;

    public Path export(BenchmarkReport report) throws IOException {
        Path directory = Path.of(properties.exportDirectory());
        Files.createDirectories(directory);

        Path file = directory.resolve(report.runId() + ".json");
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), report);

        log.info("Rapport de benchmark exporté : {}", file.toAbsolutePath());
        return file;
    }
}
