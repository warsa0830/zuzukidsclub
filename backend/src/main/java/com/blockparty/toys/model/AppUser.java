package com.blockparty.toys.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    @Column(unique = true, nullable = false) public String email;
    public String phone;
    /** True once the owner proved the number with an OTP (at sign-up or OTP login). */
    @Column(columnDefinition = "boolean default false not null") public boolean phoneVerified;
    @JsonIgnore public String passwordHash;
    public String role = "CUSTOMER";
    @JsonIgnore @Column(unique = true) public String token;
    /** When the login token stops working: 30 days for customers, 12 hours for staff. */
    @JsonIgnore public Instant tokenExpiresAt;
}
