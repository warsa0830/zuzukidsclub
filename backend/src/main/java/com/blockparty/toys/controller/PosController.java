package com.blockparty.toys.controller;

import com.blockparty.toys.dto.OrderRequest;
import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.InvoiceNumbers;
import com.blockparty.toys.service.StockService;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Counter billing: a sale made in the physical shop. It uses the same stock as the website. */
@RestController
@RequestMapping("/api/admin/pos")
public class PosController {

    public record Sale(String customerName, String customerPhone, String payment, Integer discount, List<OrderRequest.Item> items) {}

    private final ToyRepository toys;
    private final OrderRepository orders;
    private final StockService stock;
    private final InvoiceNumbers numbers;
    private final Auth auth;

    public PosController(ToyRepository toys, OrderRepository orders, StockService stock, InvoiceNumbers numbers, Auth auth) {
        this.toys = toys;
        this.orders = orders;
        this.stock = stock;
        this.numbers = numbers;
        this.auth = auth;
    }

    @PostMapping("/sale")
    @Transactional
    public Map<String, Object> sale(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Sale s) {
        AppUser admin = auth.admin(h);
        if (s.items() == null || s.items().isEmpty()) bad("The bill is empty");
        if (!List.of("CASH", "UPI", "CARD").contains(s.payment())) bad("Choose how the customer paid");
        String phone = s.customerPhone() == null ? "" : s.customerPhone().trim();
        if (!phone.isEmpty() && !phone.matches("[6-9]\\d{9}")) bad("Enter a 10-digit mobile number");

        String oid = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        int sub = 0;
        List<Order.Line> lines = new ArrayList<>();
        for (var it : s.items()) {
            if (it.qty() < 1 || it.qty() > 999) bad("Invalid quantity");
            Toy t = toys.findById(it.id()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "A toy on the bill no longer exists"));
            if (t.stock < it.qty()) bad(t.stock == 0 ? t.name + " is sold out" : "Only " + t.stock + " left of " + t.name);
            stock.change(t, -it.qty(), "STORE_SALE", oid, admin.email);
            sub += t.price * it.qty();
            Order.Line l = new Order.Line();
            l.toyId = t.id;
            l.name = t.name;
            l.price = t.price;
            l.qty = it.qty();
            l.gstRate = t.gstRate;
            lines.add(l);
        }
        int disc = s.discount() == null ? 0 : s.discount();
        if (disc < 0 || disc > sub) bad("The discount cannot be more than the bill");

        Order o = new Order();
        o.id = oid;
        o.userId = null;
        o.channel = "STORE";
        o.name = s.customerName() == null || s.customerName().isBlank() ? "Walk-in customer" : s.customerName().trim();
        o.email = "";
        o.phone = phone;
        o.address = "In-store sale";
        o.city = "";
        o.pincode = "";
        o.paymentMethod = s.payment();
        o.status = "DELIVERED";
        o.subtotal = sub;
        o.delivery = 0;
        o.discount = disc;
        o.total = sub - disc;
        o.items = lines;
        numbers.assign(o);
        orders.save(o);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("orderId", o.id);
        res.put("invoiceNo", o.invoiceNo);
        res.put("total", o.total);
        return res;
    }

    private static void bad(String m) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }
}
