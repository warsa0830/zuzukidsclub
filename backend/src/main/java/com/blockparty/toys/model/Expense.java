package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

/** One real expense the owner entered by hand, for example an ads top-up or a box of packing material. */
@Entity
@Table(name = "expenses")
public class Expense {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public LocalDate spentOn;
    @Column(length = 20) public String category; // MARKETING, PACKAGING, SHIPPING or OTHER
    public int amount;
    @Column(length = 200) public String note;
    public Instant createdAt = Instant.now();
}
