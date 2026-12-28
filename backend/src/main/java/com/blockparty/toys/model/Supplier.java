package com.blockparty.toys.model;

import jakarta.persistence.*;

@Entity
@Table(name = "suppliers")
public class Supplier {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(length = 120, nullable = false) public String name;
    @Column(length = 15) public String phone;
    @Column(length = 15) public String gstin;
    @Column(length = 200) public String address;
}
