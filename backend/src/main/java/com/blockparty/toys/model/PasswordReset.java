package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "password_resets")
public class PasswordReset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long userId;
    @Column(unique = true) public String tokenHash; // only a hash is stored, never the token itself
    public Instant expiresAt;
    public boolean used;
}
