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
    private static final Path PYTHON = PROJECT_ROOT.resolve("parser-service/venv/Scripts/python.exe");    private static final Path SPLIT_SCRIPT = PROJECT_ROOT.resolve("src/main/resources/python/split_blocks.py");
    private static final Path PARSE_SCRIPT = PROJECT_ROOT.resolve("src/main/resources/python/parse_blocks.py");
    private static final Path MARKDOWN_OUTPUT = PROJECT_ROOT.resolve("output_final002.md");

    @Override
    public String extractText(MultipartFile file) throws Exception {
        Path tempPdf = Files.createTempFile("upload-", ".pdf");
        file.transferTo(tempPdf.toFile());

        log.info("PDF recu : {}", tempPdf);

        return extractText(tempPdf);
    }

    private static final int MAX_PARSE_ATTEMPTS = 3;

    public String extractText(Path pdfPath) throws Exception {
        log.info("PDF a parser : {}", pdfPath);

        runPythonProcess(SPLIT_SCRIPT, pdfPath.toAbsolutePath().toString());
        log.info("Decoupage termine");

        runParseWithRetry();
        log.info("Parsing termine");

        return Files.readString(MARKDOWN_OUTPUT);
    }

    // Le moteur natif de Docling (RapidOCR/torch) crashe parfois (std::bad_alloc / violation
    // d'acces memoire) sur certaines pages, de facon non deterministe : le meme PDF peut passer
    // au 2e essai sans qu'aucun code n'ait change. On relance donc le script tel quel plutot que
    // de remonter une erreur au premier crash.
    private void runParseWithRetry() throws Exception {
        for (int attempt = 1; attempt <= MAX_PARSE_ATTEMPTS; attempt++) {
            try {
                runPythonProcess(PARSE_SCRIPT, MARKDOWN_OUTPUT.toAbsolutePath().toString());
                return;
            } catch (IllegalStateException e) {
                if (attempt == MAX_PARSE_ATTEMPTS) {
                    throw e;
                }
                log.warn("parse_blocks.py a echoue (tentative {}/{}), nouvel essai : {}",
                        attempt, MAX_PARSE_ATTEMPTS, e.getMessage());
            }
        }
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
