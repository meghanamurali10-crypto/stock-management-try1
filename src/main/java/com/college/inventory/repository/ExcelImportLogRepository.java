package com.college.inventory.repository;

import com.college.inventory.entity.ExcelImportLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExcelImportLogRepository extends JpaRepository<ExcelImportLog, Long> {

    List<ExcelImportLog> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<ExcelImportLog> findAllByOrderByCreatedAtDesc();
}
