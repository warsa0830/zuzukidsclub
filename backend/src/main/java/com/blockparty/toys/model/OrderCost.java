package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * The costs of one order, saved the first time the order counts as a sale.
 * Later changes to a toy's cost price or to the cost settings do not change old orders.
 * Kept apart from Order so these numbers can never reach a customer.
 */
@Entity
@Table(name = "order_costs")
public class OrderCost {
    @Id @Column(name = "order_id") public String orderId;
    public int toyCost;        // what the toys in this order cost us
    public int courier;        // courier charge for this order
    public int packaging;      // box, tape, filler
    public int paymentCharge;  // gateway or cash-on-delivery charge
    @Column(columnDefinition = "integer default 0 not null") public int otherCost; // gift wrap, insurance, anything else for this order
    @Column(columnDefinition = "integer default 0 not null") public int actual;    // 1 once the owner has typed the real costs
    public int missingCost;    // toy lines that had no cost price when this was saved
    public Instant savedAt = Instant.now();
}
