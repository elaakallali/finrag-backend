package com.talan.finrag.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import com.talan.finrag.service.IParsingService;
@Service
public class ParsingService implements IParsingService {

    public String extractText(MultipartFile file) throws Exception {
        String pythonExe =
                "parser-service/venv/Scripts/python.exe";
        Path tempPdf = Files.createTempFile("upload-", ".pdf");

        file.transferTo(tempPdf.toFile());

        System.out.println("PDF reçu : " + tempPdf);

        // =========================
        // 1. Découpage du PDF
        // =========================

        ProcessBuilder splitProcess = new ProcessBuilder(
                "parser-service\\venv\\Scripts\\python.exe",
                "src\\main\\resources\\python\\split_blocks.py",
                tempPdf.toAbsolutePath().toString()
        );

        splitProcess.redirectErrorStream(true);

        Process p1 = splitProcess.start();

        BufferedReader splitReader =
                new BufferedReader(
                        new InputStreamReader(p1.getInputStream())
                );

        String line;

        while ((line = splitReader.readLine()) != null) {
            System.out.println(line);
        }

        p1.waitFor();

        System.out.println("Code retour split = " + p1.exitValue());
        System.out.println("Découpage terminé");

        // =========================
        // 2. Parsing Docling
        // =========================

        ProcessBuilder parseProcess = new ProcessBuilder(
                "parser-service\\venv\\Scripts\\python.exe",
                "src\\main\\resources\\python\\parse_blocks.py"
        );

        parseProcess.redirectErrorStream(true);

        Process p2 = parseProcess.start();

        BufferedReader parseReader =
                new BufferedReader(
                        new InputStreamReader(p2.getInputStream())
                );

        while ((line = parseReader.readLine()) != null) {
            System.out.println(line);
        }

        p2.waitFor();

        System.out.println("Code retour parse = " + p2.exitValue());
        System.out.println("Parsing terminé");



        // =========================
        // 3. Lecture du markdown
        // =========================

        Path markdownPath =
                Path.of(System.getProperty("user.dir"))
                        .resolve("output_final002.md");

        return Files.readString(markdownPath);
    }
}