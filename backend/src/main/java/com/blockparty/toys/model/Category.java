package com.blockparty.toys.model;

import jakarta.persistence.*;

/** A main category (parentId is null) or a sub-category (parentId is the main category's id). */
@Entity
@Table(name = "categories")
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String name;
    public Long parentId;
    public int position;
    @Column(length = 300) public String image; // photo on the "Shop by category" card
}
