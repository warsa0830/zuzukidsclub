package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A timed sale: chosen toys get a percentage or rupee discount between two moments. The Offers page lists the toys and counts down to the end. */
@Entity
@Table(name = "offers")
public class Offer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(length = 80) public String title;
    @Column(length = 10) public String discountType = "PERCENT";   // PERCENT or FLAT (rupees off each toy)
    public int discountValue;
    @Column(length = 4000) public String toyIds = "";              // comma separated toy ids that are in this offer
    public Instant startsAt;
    public Instant endsAt;
    public boolean active = true;                                   // the admin can switch an offer off before it ends
    public Instant createdAt = Instant.now();
}
