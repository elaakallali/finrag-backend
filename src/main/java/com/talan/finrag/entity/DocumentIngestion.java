package com.talan.finrag.entity;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_ingestion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentIngestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String filename;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentType documentType;

    @Column(nullable = false)
    private String chunkingStrategy;

    private Integer chunkSize;

    private Integer overlap;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IngestionStatus status;

    /** Étape courante du pipeline (upload, parsing, chunking, storage, saving). */
    private String currentStep;

    private Integer chunkCount;

    @Column(nullable = false)
    private Instant uploadedAt;

    private Long durationMs;

    @Column(length = 2000)
    private String errorMessage;

    // ============================================================
    // STOCKAGE DU PDF EN BASE DE DONNEES (BLOB)
    // ============================================================
    // PostgreSQL : bytea (pas oid). columnDefinition force le bon type en base.
    @Basic(fetch = FetchType.LAZY)
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "file_data", columnDefinition = "bytea")
    private byte[] fileData;

    // Type MIME : "application/pdf" — permet au navigateur de savoir comment afficher le fichier
    private String contentType;

    // Taille en octets — utile pour afficher la taille sans charger tout le BLOB
    private Long fileSize;

    // Ancien chemin disque (legacy) — plus utilise pour les nouveaux uploads
    private String storedPath;

    /**
     * Discussion a laquelle appartient ce document (rapports user).
     * null = reglementation admin (globale) ou ancien document sans conversation.
     * Vraie jointure JPA : FK conversation_id → conversation.id
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id")
    private Conversation conversation;
}
