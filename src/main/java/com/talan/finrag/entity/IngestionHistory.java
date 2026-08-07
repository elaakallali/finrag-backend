package com.talan.finrag.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "ingestion_history")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String documentName;

    private String regulationType;

    private String strategy;

    private int chunkCount;

    private boolean success;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private String filePath;

    @CreationTimestamp
    private Instant createdAt;
}
