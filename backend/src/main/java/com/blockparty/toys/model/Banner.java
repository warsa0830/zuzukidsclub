package com.blockparty.toys.model;

import jakarta.persistence.*;

/** One slide of the home page banner: a photo or a video with a title and a button. */
@Entity
@Table(name = "banners")
public class Banner {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String title;
    public String subtitle;
    public String buttonText = "Shop now";
    @Column(length = 500) public String linkUrl;
    public String mediaType = "IMAGE"; // IMAGE or VIDEO
    @Column(length = 1000) public String mediaUrl;
    public String layout = "SPLIT";    // SPLIT (photo on the right) or FULL (full-width photo or video)
    public boolean active = true;
    @Column(length = 1000) public String mobileUrl; // optional photo for phones
    public String startDate; // optional, yyyy-MM-dd: show from this day
    public String endDate;   // optional, yyyy-MM-dd: hide after this day
    public int position;
    public String placement; // empty: top slider. A category name, or "Age: ...", shows it in that place instead
}
