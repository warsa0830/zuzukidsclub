package com.blockparty.toys.repository;

import com.blockparty.toys.model.Review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByToyIdAndStatusOrderByCreatedAtDesc(Long toyId, String status);
    List<Review> findAllByOrderByCreatedAtDesc();
    boolean existsByToyIdAndUserId(Long toyId, Long userId);
    long countByStatus(String status);

    /** One row per toy: toy id, average stars, number of approved reviews. */
    @Query("select r.toyId, avg(r.rating), count(r) from Review r where r.status = 'APPROVED' group by r.toyId")
    List<Object[]> stats();
}
