package com.blockparty.toys.model;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name = "purchases")
public class Purchase {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Instant createdAt = Instant.now();
    public Long supplierId, toyId;
    public String supplier, toy, color;
    public int qty, unitCost;
}
