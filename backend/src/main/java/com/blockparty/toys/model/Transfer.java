package com.blockparty.toys.model;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name = "store_transfers")
public class Transfer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Instant createdAt = Instant.now();
    public Long toyId;
    public String store, toy, color;
    public int qty; // + sent to store, - returned
}
