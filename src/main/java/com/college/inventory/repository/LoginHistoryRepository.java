package com.college.inventory.repository;

import com.college.inventory.entity.LoginHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {

    List<LoginHistory> findTop100ByOrderByCreatedAtDesc();

    List<LoginHistory> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("""
        SELECT l FROM LoginHistory l
        LEFT JOIN FETCH l.user u
        WHERE (:userId IS NULL OR u.id = :userId)
          AND (:fromDate IS NULL OR l.createdAt >= :fromDate)
          AND (:toDate IS NULL OR l.createdAt <= :toDate)
        ORDER BY l.createdAt DESC
        """)
    List<LoginHistory> searchLogins(
        @Param("userId") Long userId,
        @Param("fromDate") LocalDateTime fromDate,
        @Param("toDate") LocalDateTime toDate
    );
}
