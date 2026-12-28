package com.blockparty.toys.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A named running number, used for invoice numbers. */
@Entity
@Table(name = "counters")
public class Counter {
    @Id public String name;
    @Column(name = "counter_value") public long value; // "value" is a reserved word in H2, so the column has another name

    public Counter() {}

    public Counter(String name, long value) {
        this.name = name;
        this.value = value;
    }
}
