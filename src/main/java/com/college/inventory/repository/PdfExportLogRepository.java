package com.college.inventory.repository;

import com.college.inventory.entity.PdfExportLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PdfExportLogRepository extends JpaRepository<PdfExportLog, Long> {

    List<PdfExportLog> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<PdfExportLog> findAllByOrderByCreatedAtDesc();
}
