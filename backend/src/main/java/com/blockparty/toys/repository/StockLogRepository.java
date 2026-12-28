package com.blockparty.toys.repository;

import com.blockparty.toys.model.StockLog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockLogRepository extends JpaRepository<StockLog, Long> {
    List<StockLog> findTop500ByOrderByIdDesc();
}
