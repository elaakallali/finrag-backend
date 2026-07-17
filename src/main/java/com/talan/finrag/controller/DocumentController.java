package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentPageDto;
import com.talan.finrag.dto.IngestionProgressDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.IngestionStepDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IDocumentHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * API documents utilisee par Angular (admin + affichage PDF).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    // Service qui gere historique, upload BLOB et pipeline d'ingestion
    private final IDocumentHistoryService documentHistoryService;

    // Liste paginee des reglementations (avec recherche optionnelle par nom)
    @GetMapping("/documents")
    public ResponseEntity<DocumentPageDto> listDocuments(
            @RequestParam(required = false) String name,
            @RequestParam(defaultValue = "0") int page
    ) {
        return ResponseEntity.ok(documentHistoryService.listDocuments(name, page));
    }

    // Étapes du pipeline d'ingestion (affichées pendant le spinner côté Angular)
    @GetMapping("/documents/ingestion-steps")
    public ResponseEntity<List<IngestionStepDto>> getIngestionSteps() {
        return ResponseEntity.ok(documentHistoryService.getIngestionSteps());
    }

    // Statut temps reel d'une ingestion (polling Angular)
    @GetMapping("/documents/{id}/status")
    public ResponseEntity<IngestionProgressDto> getIngestionStatus(@PathVariable UUID id) {
        return ResponseEntity.ok(documentHistoryService.getIngestionStatus(id));
    }

    // Suppression d'un document + de ses chunks vectoriels
    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> deleteDocument(@PathVariable UUID id) {
        documentHistoryService.deleteDocument(id);
        return ResponseEntity.noContent().build();
    }

    // Affiche le PDF dans le navigateur (Content-Disposition: inline)
    @GetMapping(value = "/documents/{id}/view", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> viewDocument(@PathVariable UUID id) {
        byte[] fileData = documentHistoryService.getDocumentBytes(id);
        String filename = documentHistoryService.getDocumentFilename(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(fileData);
    }

    // Telecharge le PDF (Content-Disposition: attachment)
    @GetMapping(value = "/documents/{id}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadDocument(@PathVariable UUID id) {
        byte[] fileData = documentHistoryService.getDocumentBytes(id);
        String filename = documentHistoryService.getDocumentFilename(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(fileData);
    }

    // Upload d'un rapport financier → store fin_report
    @PostMapping("/report/ingest")
    public ResponseEntity<IngestionResponseDto> ingestReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "TABLE_AWARE") String strategy,
            @RequestParam(required = false) Integer chunkSize,
            @RequestParam(required = false) Integer overlap
    ) {
        IngestionResponseDto response = documentHistoryService.ingest(
                file,
                DocumentType.REPORT,
                strategy,
                chunkSize,
                overlap
        );
        return toIngestionResponse(response);
    }

    // Upload d'une reglementation → store fin_regulation (page Admin)
    @PostMapping("/regulation/ingest")
    public ResponseEntity<IngestionResponseDto> ingestRegulation(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "TABLE_AWARE") String strategy,
            @RequestParam(required = false) Integer chunkSize,
            @RequestParam(required = false) Integer overlap
    ) {
        IngestionResponseDto response = documentHistoryService.ingest(
                file,
                DocumentType.REGULATION,
                strategy,
                chunkSize,
                overlap
        );
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    // 201 si succes, 500 si echec d'ingestion
    private ResponseEntity<IngestionResponseDto> toIngestionResponse(IngestionResponseDto response) {
        if (response.success()) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
