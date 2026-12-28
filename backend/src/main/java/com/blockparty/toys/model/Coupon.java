package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

/** A discount code the customer types at checkout, for example WELCOME100 = Rs 100 off for new customers. */
@Entity
@Table(name = "coupons")
public class Coupon {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(unique = true, length = 30) public String code;       // always stored in capitals
    @Column(length = 200) public String description;              // shown to the customer, e.g. "Rs 100 off for new customers"
    @Column(length = 10) public String type = "FLAT";             // FLAT (rupees off) or PERCENT
    public int value;                                             // rupees, or percent
    public int minOrder;                                          // items total must reach this (0 = no minimum)
    public int minQty;                                            // bag must hold at least this many toys, e.g. "buy 3 or more" (0 = no rule)
    public int maxDiscount;                                       // upper limit for PERCENT coupons (0 = no limit)
    public boolean newCustomersOnly;                              // only for customers with no earlier order
    public boolean oncePerCustomer = true;
    public int usageLimit;                                        // total uses allowed (0 = unlimited)
    @Column(length = 1000) public String toyIds = "";             // comma separated toy ids; empty = every toy
    public boolean active = true;
    public boolean showPublic = true;                             // list it at checkout so customers can tap it
    public Instant expiresAt;                                     // empty = never expires
    public Instant createdAt = Instant.now();
}
