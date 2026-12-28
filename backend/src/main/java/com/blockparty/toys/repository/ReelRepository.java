package com.blockparty.toys.repository;

import com.blockparty.toys.model.Reel;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReelRepository extends JpaRepository<Reel, Long> {
    List<Reel> findByActiveTrueOrderByIdDesc();
    List<Reel> findAllByOrderByIdDesc();
}
