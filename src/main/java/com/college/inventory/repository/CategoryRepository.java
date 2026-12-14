package com.college.inventory.repository;

import com.college.inventory.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    Optional<Category> findByCode(String code);

    Optional<Category> findByNameIgnoreCase(String name);
}
