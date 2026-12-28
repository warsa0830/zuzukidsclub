package com.blockparty.toys.repository;

import com.blockparty.toys.model.Enquiry;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long> {
    List<Enquiry> findAllByOrderByCreatedAtDesc();
    long countByStatus(String status);
}
