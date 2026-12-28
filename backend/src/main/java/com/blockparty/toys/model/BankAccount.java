package com.blockparty.toys.model;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name = "bank_accounts")
public class BankAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Instant createdAt = Instant.now();
    public String bank, holder, accountNo, ifsc;
}
