package com.college.inventory.repository;

import com.college.inventory.entity.StockBook;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface StockBookRepository extends JpaRepository<StockBook, Long> {

    List<StockBook> findByItemIdOrderByEntryDateDesc(Long itemId);

    List<StockBook> findByItemIdAndEntryDateBetweenOrderByEntryDateAsc(
        Long itemId,
        LocalDateTime start,
        LocalDateTime end
    );

    List<StockBook> findByEntryDateBetweenOrderByEntryDateAsc(
        LocalDateTime start,
        LocalDateTime end
    );
}
