package com.blockparty.toys.repository;

import com.blockparty.toys.model.Banner;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BannerRepository extends JpaRepository<Banner, Long> {
    List<Banner> findByActiveTrueOrderByPositionAscIdAsc();
    List<Banner> findAllByOrderByPositionAscIdAsc();
}
