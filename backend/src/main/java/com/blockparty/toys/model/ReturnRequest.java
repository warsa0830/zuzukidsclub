package com.blockparty.toys.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A customer's request to return some or all of the toys of a delivered order. */
@Entity
@Table(name = "return_requests")
public class ReturnRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String orderId;
    public Long userId;
    @Column(length = 30) public String reason;
    @Column(length = 300) public String note;          // what the customer wrote
    @Column(length = 20) public String status = "REQUESTED"; // REQUESTED, APPROVED, REJECTED, COMPLETED, WITHDRAWN
    @Column(length = 300) public String adminNote;     // what we tell the customer
    @Column(length = 12) public String itemCondition;  // RESELLABLE or DAMAGED, set when the toys arrive back
    public int suggestedRefund;                        // value of the returned toys, after the order discount
    public int refundAmount;                           // what was really refunded
    public int returnCourier;                          // what we paid to bring the toys back
    public int costRecovered;                          // toy cost put back into stock (resellable toys only)
    public Instant createdAt = Instant.now();
    public Instant decidedAt;
    public Instant completedAt;
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "return_items")
    public List<Item> items = new ArrayList<>();

    @Embeddable
    public static class Item {
        public Long toyId;
        public String name;
        public int price;
        public int qty;
    }
}
