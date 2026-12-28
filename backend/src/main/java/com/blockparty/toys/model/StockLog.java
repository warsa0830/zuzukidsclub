package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

/** One line of stock history: who or what changed a toy's stock, and by how much. */
@Entity
@Table(name = "stock_log")
public class StockLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long toyId;
    public String toyName;
    public int delta;
    public int stockAfter;
    public String reason; // ONLINE_ORDER, STORE_SALE, ADMIN_ADJUST, CANCEL_RESTOCK
    public String ref;    // order number, if any
    public String byWho;
    public Instant createdAt = Instant.now();
}
