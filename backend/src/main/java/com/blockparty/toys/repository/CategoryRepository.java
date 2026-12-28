package com.blockparty.toys.repository;

import com.blockparty.toys.model.Category;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findAllByOrderByPositionAscIdAsc();
    Optional<Category> findByNameIgnoreCaseAndParentIdIsNull(String name);
    Optional<Category> findByNameIgnoreCaseAndParentId(String name, Long parentId);
}
