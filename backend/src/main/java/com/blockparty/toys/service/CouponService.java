package com.blockparty.toys.service;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Coupon;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.CouponRepository;
import com.blockparty.toys.repository.OrderRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

/** Checks a coupon code against the bag and works out the rupees off. Used by the "Apply" button and again when the order is placed. */
@Service
public class CouponService {

    /** Orders that count as an earlier purchase (an abandoned payment does not). */
    private static final Set<String> REAL = Set.of("PLACED", "PAID", "SHIPPED", "DELIVERED");

    public record Result(Coupon coupon, int discount) {}
    /** One bag line: the toy and how many. */
    public record Line(Toy toy, int qty, int unit) {} // unit = price of one toy right now (offer price while an offer is live)

    private final CouponRepository coupons;
    private final OrderRepository orders;

    public CouponService(CouponRepository coupons, OrderRepository orders) {
        this.coupons = coupons;
        this.orders = orders;
    }

    /** Should this customer (null = not logged in) be offered the coupon on screen? New-customer coupons are hidden from people who already bought. */
    public boolean visibleTo(AppUser user, Coupon cp) {
        if (!cp.active || (cp.expiresAt != null && cp.expiresAt.isBefore(Instant.now()))) return false;
        if (cp.usageLimit > 0 && orders.countByCouponCodeAndStatusNot(cp.code, "CANCELLED") >= cp.usageLimit) return false;
        if (user == null) return true; // not logged in yet: they may well be new
        if (cp.newCustomersOnly && orders.countByUserIdAndStatusIn(user.id, REAL) > 0) return false;
        if (cp.oncePerCustomer && orders.countByUserIdAndCouponCodeAndStatusNot(user.id, cp.code, "CANCELLED") > 0) return false;
        return true;
    }

    public static Set<Long> ids(String csv) {
        Set<Long> out = new HashSet<>();
        if (csv == null) return out;
        for (String p : csv.split(",")) {
            try { if (!p.isBlank()) out.add(Long.parseLong(p.trim())); } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** @param itemsTotal items total of the whole bag, before any discount; @param otherDiscount rupees already taken off by the bag discount */
    public Result evaluate(AppUser user, String code, List<Line> lines, int itemsTotal, int otherDiscount) {
        String c = code == null ? "" : code.trim().toUpperCase();
        if (c.isEmpty()) throw bad("Enter a coupon code");
        Coupon cp = coupons.findByCodeIgnoreCase(c).orElseThrow(() -> bad("This coupon code is not valid"));
        if (!cp.active) throw bad("This coupon is not active");
        if (cp.expiresAt != null && cp.expiresAt.isBefore(Instant.now())) throw bad("This coupon has expired");
        if (cp.usageLimit > 0 && orders.countByCouponCodeAndStatusNot(cp.code, "CANCELLED") >= cp.usageLimit)
            throw bad("This coupon has been fully used");
        if (cp.newCustomersOnly && orders.countByUserIdAndStatusIn(user.id, REAL) > 0)
            throw bad("This coupon is only for new customers");
        if (cp.oncePerCustomer && orders.countByUserIdAndCouponCodeAndStatusNot(user.id, cp.code, "CANCELLED") > 0)
            throw bad("You have already used this coupon");
        if (itemsTotal < cp.minOrder) throw bad("Add items worth Rs " + (cp.minOrder - itemsTotal) + " more to use this coupon");

        int count = 0;
        for (Line l : lines) count += l.qty();
        if (cp.minQty > 0 && count < cp.minQty) throw bad("Add " + (cp.minQty - count) + " more " + (cp.minQty - count == 1 ? "toy" : "toys") + " to use this coupon (buy " + cp.minQty + " or more)");
        Set<Long> only = ids(cp.toyIds);
        int eligible = 0;
        for (Line l : lines) if (only.isEmpty() || only.contains(l.toy().id)) eligible += l.unit() * l.qty();
        if (eligible <= 0) throw bad("This coupon is not valid for the toys in your bag");

        int off = "PERCENT".equals(cp.type) ? eligible * cp.value / 100 : cp.value;
        if ("PERCENT".equals(cp.type) && cp.maxDiscount > 0) off = Math.min(off, cp.maxDiscount);
        off = Math.min(off, eligible);
        off = Math.min(off, Math.max(0, itemsTotal - otherDiscount)); // never below zero
        if (off <= 0) throw bad("This coupon gives no discount on your bag");
        return new Result(cp, off);
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
