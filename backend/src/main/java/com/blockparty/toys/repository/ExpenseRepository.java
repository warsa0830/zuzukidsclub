package com.blockparty.toys.repository;

import com.blockparty.toys.model.Expense;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {
    List<Expense> findBySpentOnBetweenOrderBySpentOnDescIdDesc(LocalDate from, LocalDate to);
}
