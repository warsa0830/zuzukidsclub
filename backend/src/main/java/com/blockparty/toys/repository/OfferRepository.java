package com.blockparty.toys.repository;

import com.blockparty.toys.model.Offer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OfferRepository extends JpaRepository<Offer, Long> {
    List<Offer> findAllByOrderByIdDesc();
}
