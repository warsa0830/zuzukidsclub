package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "enquiries")
public class Enquiry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String type; // CONTACT or BULK
    public String name;
    public String phone;
    public String email;
    public String company;
    @Column(length = 2000) public String message;
    public Instant createdAt = Instant.now();
    public String status = "NEW";
}
