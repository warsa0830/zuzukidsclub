package com.blockparty.toys.service;

import com.blockparty.toys.model.Counter;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.CounterRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;

@Component
public class InvoiceNumbers {

    private final CounterRepository counters;

    @Value("${shop.invoice-prefix}") private String prefix;

    public InvoiceNumbers(CounterRepository counters) {
        this.counters = counters;
    }

    /** Gives the order the next invoice number. Call inside a transaction. */
    public void assign(Order o) {
        Counter c = counters.lockByName("invoice").orElseGet(() -> counters.save(new Counter("invoice", 0)));
        c.value++;
        o.invoiceNo = prefix + "/" + LocalDate.now().getYear() + "/" + String.format("%05d", c.value);
        o.invoiceDate = Instant.now();
    }
}
