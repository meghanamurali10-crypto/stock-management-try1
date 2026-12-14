package com.college.inventory.repository;

import com.college.inventory.entity.StockTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface StockTransactionRepository extends JpaRepository<StockTransaction, Long> {

    List<StockTransaction> findByItemIdAndCreatedAtBetweenOrderByCreatedAtDesc(
        Long itemId,
        LocalDateTime start,
        LocalDateTime end
    );

    List<StockTransaction> findByItemIdOrderByCreatedAtDesc(Long itemId);
}
