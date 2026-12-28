package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A short toy video shown as a "reel" on the home page. */
@Entity
@Table(name = "reels")
public class Reel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String title;
    @Column(length = 1000) public String videoUrl;
    public Long toyId; // optional: the toy the video is about
    public boolean active = true;
    public Instant createdAt = Instant.now();
}
