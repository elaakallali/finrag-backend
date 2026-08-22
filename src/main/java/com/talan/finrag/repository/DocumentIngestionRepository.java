package com.talan.finrag.repository;

import com.talan.finrag.dto.DocumentSummaryDto;
import com.talan.finrag.entity.DocumentIngestion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentIngestionRepository extends JpaRepository<DocumentIngestion, UUID>,
        JpaSpecificationExecutor<DocumentIngestion> {

    List<DocumentIngestion> findAllByOrderByUploadedAtDesc();

    /** Documents rattaches a une conversation (jointure conversation_id). */
    List<DocumentIngestion> findByConversation_IdOrderByUploadedAtDesc(UUID conversationId);

    void deleteByConversation_Id(UUID conversationId);

    @Query("""
            SELECT new com.talan.finrag.dto.DocumentSummaryDto(
                d.id, d.filename, d.documentType, d.chunkingStrategy, d.chunkSize,
                d.chunkCount, d.status, d.uploadedAt, d.durationMs, d.errorMessage
            )
            FROM DocumentIngestion d
            ORDER BY d.uploadedAt DESC
            """)
    List<DocumentSummaryDto> findAllSummariesByOrderByUploadedAtDesc();

    // Charge aussi le BLOB file_data (necessaire pour /view et /download)
    @EntityGraph(attributePaths = "fileData")
    @Query("SELECT d FROM DocumentIngestion d WHERE d.id = :id")
    Optional<DocumentIngestion> findWithFileDataById(@Param("id") UUID id);
}
