package com.talan.finrag.service.impl;

import com.talan.finrag.config.ParserProperties;
import com.talan.finrag.service.IParsingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParsingService implements IParsingService {

    private final ParserProperties parserProperties;

    @Override
    public String extractText(MultipartFile file) throws Exception {
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "unknown.pdf";
        Path parserDir = resolvePath(parserProperties.baseDir());
        Path python = resolveFromBase(parserDir, parserProperties.python());
        Path splitScript = resolveFromBase(parserDir, parserProperties.scripts().split());
        Path parseScript = resolveFromBase(parserDir, parserProperties.scripts().parse());
        Path markdownPath = buildOutputPath(parserDir, filename);

        log.info("Parsing du PDF {} vers {}", filename, markdownPath);

        Path tempPdf = Files.createTempFile("upload-", ".pdf");
        file.transferTo(tempPdf.toFile());

        runPythonProcess(parserDir, python, splitScript, tempPdf.toAbsolutePath().toString());
        runPythonProcess(parserDir, python, parseScript, markdownPath.toAbsolutePath().toString());

        log.info("Parsing terminé pour {}", filename);
        return Files.readString(markdownPath);
    }

    private Path buildOutputPath(Path parserDir, String originalFilename) throws Exception {
        String baseName = originalFilename != null && !originalFilename.isBlank()
                ? originalFilename
                : "document";

        if (baseName.toLowerCase().endsWith(".pdf")) {
            baseName = baseName.substring(0, baseName.length() - 4);
        }

        baseName = baseName.replaceAll("[\\\\/:*?\"<>|]", "_");

        Path outputDir = resolveFromBase(parserDir, parserProperties.outputDir());
        Files.createDirectories(outputDir);
        return outputDir.resolve(baseName + ".md");
    }

    private void runPythonProcess(Path workingDir, Path python, Path script, String... args) throws Exception {
        String[] command = new String[2 + args.length];
        command[0] = python.toString();
        command[1] = script.toString();
        System.arraycopy(args, 0, command, 2, args.length);

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(workingDir.toFile());
        processBuilder.redirectErrorStream(true);

        Process process = processBuilder.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.debug("[{}] {}", script.getFileName(), line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            log.error("Script {} terminé avec le code {}", script.getFileName(), exitCode);
            throw new IllegalStateException(
                    "Le script " + script.getFileName() + " a échoué avec le code " + exitCode);
        }
    }

    private Path resolveFromBase(Path baseDir, String configuredPath) {
        Path path = Path.of(configuredPath);
        if (path.isAbsolute()) {
            return path.normalize();
        }
        return baseDir.resolve(path).normalize();
    }

    private Path resolvePath(String configuredPath) {
        Path path = Path.of(configuredPath);
        if (!path.isAbsolute()) {
            path = Path.of(System.getProperty("user.dir")).resolve(path);
        }
        return path.normalize();
    }
}
