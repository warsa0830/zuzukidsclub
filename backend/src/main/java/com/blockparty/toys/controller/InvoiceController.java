package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Counter;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.CounterRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tax invoice data for an order. The customer who placed the order and any admin can read it.
 * When an admin opens it the first time, an invoice number is created.
 */
@RestController
@RequestMapping("/api/orders")
public class InvoiceController {

    private final OrderRepository orders;
    private final CounterRepository counters;
    private final Auth auth;

    @Value("${shop.name}") private String shopName;
    @Value("${shop.address}") private String shopAddress;
    @Value("${shop.gstin}") private String shopGstin;
    @Value("${shop.phone}") private String shopPhone;
    @Value("${shop.email}") private String shopEmail;
    @Value("${shop.invoice-prefix}") private String prefix;

    public InvoiceController(OrderRepository orders, CounterRepository counters, Auth auth) {
        this.orders = orders;
        this.counters = counters;
        this.auth = auth;
    }

    @GetMapping("/{id}/invoice")
    @Transactional
    public Map<String, Object> invoice(@RequestHeader(value = "Authorization", required = false) String h,
                                       @PathVariable String id) {
        AppUser u = auth.user(h);
        boolean admin = "ADMIN".equals(u.role);
        Order o = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!admin && !u.id.equals(o.userId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        if (o.invoiceNo == null) {
            if (!admin) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Your invoice is not ready yet.");
            Counter c = counters.lockByName("invoice").orElseGet(() -> counters.save(new Counter("invoice", 0)));
            c.value++;
            o.invoiceNo = prefix + "/" + LocalDate.now().getYear() + "/" + String.format("%05d", c.value);
            o.invoiceDate = Instant.now();
        }
        Map<String, Object> shop = new LinkedHashMap<>();
        shop.put("name", shopName);
        shop.put("address", shopAddress);
        shop.put("gstin", shopGstin);
        shop.put("phone", shopPhone);
        shop.put("email", shopEmail);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("shop", shop);
        res.put("invoiceNo", o.invoiceNo);
        res.put("invoiceDate", o.invoiceDate);
        res.put("order", o);
        return res;
    }
}
