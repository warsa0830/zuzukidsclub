package com.blockparty.toys.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order {
    @Id public String id;
    public Long userId;
    public String name;
    public String email;
    public String phone;
    public String address;
    public String city;
    @Column(length = 60) public String state;
    @Column(length = 120) public String house;    // flat / house no. and building (the address in parts, so a saved address can be edited)
    @Column(length = 120) public String area;     // area, street, colony
    @Column(length = 80) public String landmark;
    public String pincode;
    public String paymentMethod;
    public String status;
    public int subtotal;
    public int delivery;      // delivery + cash-on-delivery charge together (reports count both as money collected)
    @Column(columnDefinition = "integer default 0 not null") public int codFee; // the cash-on-delivery part of "delivery"
    public int total;
    @Column(length = 30) public String gateway;   // which payment company this order used
    @Column(length = 80) public String paymentRef; // its latest payment link
    @Column(length = 80) public String paidRef;    // the link that was paid
    @Column(columnDefinition = "boolean default false not null") public boolean refundDue; // money arrived after the order was cancelled
    public Instant createdAt = Instant.now();
    public String invoiceNo;
    @Column(length = 10) public String channel = "ONLINE"; // ONLINE or STORE (older rows may be empty and count as ONLINE)
    @Column(columnDefinition = "integer default 0 not null") public int discount;
    @Column(length = 10) public String expectedDelivery; // yyyy-MM-dd shown to the customer as "Expected delivery by"
    @Column(length = 30) public String couponCode;   // coupon used on this order (its rupees are inside "discount")
    @Column(columnDefinition = "integer default 0 not null") public int couponDiscount;
    public Instant invoiceDate;
    public Instant shippedAt;    // set when the admin marks the order Shipped
    public Instant deliveredAt;  // set when the admin marks the order Delivered; the return window counts from here
    public Instant cancelledAt;
    @Column(length = 60) public String trackingNo; // courier tracking number (AWB): typed by the admin or created by the shipping API
    // ---- shipping API (Shiprocket) ----
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @Column(length = 200) public String notified; // customer messages already sent, e.g. "SHIPPED,OUT_FOR_DELIVERY"
    @Column(length = 80) public String courierName;      // e.g. "Delhivery Surface"
    @Column(length = 60) public String shipmentStatus;   // the courier's own status, e.g. "IN TRANSIT"
    @Column(length = 300) public String trackUrl;        // public tracking page, shown to the customer
    public Instant shipmentUpdatedAt;
    @Column(columnDefinition = "integer default 0 not null") public int shipAttempts; // grows after a cancelled shipment, keeps the courier order id unique
    // Internal ids and the courier bill never go to browsers (same idea as Toy.costPrice).
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) public Long srOrderId;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) public Long shipmentId;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @Column(length = 500) public String labelUrl;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @Column(columnDefinition = "integer default 0 not null") public int freightCharge; // what the courier charges us
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @Column(columnDefinition = "integer default 0 not null") public int codCharge;     // courier's cash-on-delivery fee
    @ElementCollection(fetch = FetchType.EAGER) @CollectionTable(name = "order_items")
    public List<Line> items = new ArrayList<>();

    @Embeddable
    public static class Line {
        public Long toyId;
        public String name;
        public int price;
        public int qty;
        @Column(name = "color_name", length = 40) public String color; // the colour the customer chose, empty when the toy has one look
        @Column(name = "gst_rate", columnDefinition = "integer default 0 not null") public int gstRate;
    }

    /** True when a courier was booked through the shipping API (shown to the admin screen so it can tell that apart from a hand-typed tracking number). */
    @JsonProperty("apiShipment")
    public boolean apiShipment() { return shipmentId != null; }
}
