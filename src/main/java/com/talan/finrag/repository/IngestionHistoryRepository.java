package com.talan.finrag.repository;

import com.talan.finrag.entity.IngestionHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface IngestionHistoryRepository
        extends JpaRepository<IngestionHistory, Long>, JpaSpecificationExecutor<IngestionHistory> {
}
