package com.college.inventory.repository;

import com.college.inventory.entity.Item;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ItemRepository extends JpaRepository<Item, Long> {

    Optional<Item> findByCode(String code);

    List<Item> findByActiveTrueOrderByNameAsc();

    List<Item> findByCategoryIdAndActiveTrueOrderByNameAsc(Long categoryId);

    @Query("SELECT i FROM Item i WHERE i.active = true AND i.quantity <= i.minStock ORDER BY i.quantity ASC")
    List<Item> findLowStockItems();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Item i WHERE i.id = :id")
    Optional<Item> findByIdForUpdate(@Param("id") Long id);
}
