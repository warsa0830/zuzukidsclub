package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A customer's rating and comment on a toy, with optional photos and videos. It shows in the shop straight away; the admin can hide or delete it. */
@Entity
@Table(name = "reviews")
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long toyId;
    public Long userId;
    @Column(length = 80) public String userName;
    public int rating;                                   // 1 to 5 stars
    @Column(length = 2000) public String comment;
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "review_media") @OrderColumn
    @Column(name = "url", length = 300) public List<String> media = new ArrayList<>();
    @Column(length = 12) public String status = "APPROVED"; // APPROVED (showing) or HIDDEN
    public boolean verified;                             // the customer bought this toy from us
    public Instant createdAt = Instant.now();
}
