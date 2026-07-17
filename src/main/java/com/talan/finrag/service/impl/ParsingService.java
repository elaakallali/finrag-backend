package com.talan.finrag.service.impl;

import com.talan.finrag.service.IParsingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Service
public class ParsingService implements IParsingService {

    private static final Path PROJECT_ROOT = Path.of(System.getProperty("user.dir"));
    private static final Path PYTHON = PROJECT_ROOT.resolve("src/main/resources/python/venv/Scripts/python.exe");
    private static final Path SPLIT_SCRIPT = PROJECT_ROOT.resolve("src/main/resources/python/split_blocks.py");
    private static final Path PARSE_SCRIPT = PROJECT_ROOT.resolve("src/main/resources/python/parse_blocks.py");
    private static final Path MARKDOWN_OUTPUT = PROJECT_ROOT.resolve("output_final002.md");

    @Override
    public String extractText(MultipartFile file) throws Exception {
        Path tempPdf = Files.createTempFile("upload-", ".pdf");
        file.transferTo(tempPdf.toFile());

        log.info("[PARSING] PDF temporaire : {}", tempPdf.getFileName());

        log.info("[PARSING] Decoupage du PDF en blocs...");
        runPythonProcess(SPLIT_SCRIPT, tempPdf.toAbsolutePath().toString());
        log.info("[PARSING] Decoupage termine");

        log.info("[PARSING] Conversion des blocs en markdown...");
        runPythonProcess(PARSE_SCRIPT, MARKDOWN_OUTPUT.toAbsolutePath().toString());
        log.info("[PARSING] Markdown genere : {}", MARKDOWN_OUTPUT.getFileName());

        return Files.readString(MARKDOWN_OUTPUT);
    }

    private void runPythonProcess(Path script, String... args) throws Exception {
        String[] command = new String[2 + args.length];
        command[0] = PYTHON.toString();
        command[1] = script.toString();
        System.arraycopy(args, 0, command, 2, args.length);

        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);

        Process process = processBuilder.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.info("[{}] {}", script.getFileName(), line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IllegalStateException(
                    "Le script " + script.getFileName() + " a echoue avec le code " + exitCode);
        }
    }
}
