package com.blockparty.toys.repository;

import com.blockparty.toys.model.Toy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ToyRepository extends JpaRepository<Toy, Long> {
    List<Toy> findByActiveTrueOrderByIdAsc();
    List<Toy> findByCategory(String category);
    List<Toy> findByActiveTrueAndStockLessThanEqualOrderByStockAsc(int stock);
    List<Toy> findByCategoryAndSubCategory(String category, String subCategory);
}
