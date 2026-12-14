package com.college.inventory.repository;

import com.college.inventory.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

    Optional<Department> findByCode(String code);

    Optional<Department> findByIsAdminDepartmentTrue();

    List<Department> findByIsAdminDepartmentFalseOrderByNameAsc();
}
