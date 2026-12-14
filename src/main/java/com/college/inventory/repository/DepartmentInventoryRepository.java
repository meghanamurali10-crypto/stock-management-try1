package com.college.inventory.repository;

import com.college.inventory.entity.DepartmentInventory;
import com.college.inventory.entity.DepartmentInventoryId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DepartmentInventoryRepository extends JpaRepository<DepartmentInventory, DepartmentInventoryId> {

    @Query("""
        SELECT di FROM DepartmentInventory di
        JOIN FETCH di.item i
        JOIN FETCH i.category
        WHERE di.department.id = :departmentId
        ORDER BY i.name ASC
        """)
    List<DepartmentInventory> findByDepartmentId(@Param("departmentId") Long departmentId);

    Optional<DepartmentInventory> findByDepartmentIdAndItemId(Long departmentId, Long itemId);
}
