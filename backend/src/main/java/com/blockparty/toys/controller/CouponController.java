package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Coupon;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.CouponRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.model.Offer;
import com.blockparty.toys.service.CouponService;
import com.blockparty.toys.service.OfferService;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

/** Coupons: customers apply a code at checkout, the admin creates and switches them off. */
@RestController
public class CouponController {

    public record ApplyRequest(String code, List<Item> items) { public record Item(long id, int qty) {} }

    private final CouponRepository repo;
    private final OrderRepository orders;
    private final ToyRepository toys;
    private final CouponService svc;
    private final SettingsController settings;
    private final OfferService offers;
    private final Auth auth;

    public CouponController(CouponRepository repo, OrderRepository orders, ToyRepository toys, CouponService svc, SettingsController settings, OfferService offers, Auth auth) {
        this.offers = offers;
        this.repo = repo;
        this.orders = orders;
        this.toys = toys;
        this.svc = svc;
        this.settings = settings;
        this.auth = auth;
    }

    /** Offers the customer can tap at checkout (only coupons marked "show at checkout"). */
    @GetMapping("/api/coupons/public")
    public List<Map<String, Object>> publicList(@RequestHeader(value = "Authorization", required = false) String ah) {
        AppUser who = null;
        try { who = auth.user(ah); } catch (Exception ignored) { /* not logged in: show the offers a new visitor could use */ }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Coupon c : repo.findByActiveTrueAndShowPublicTrueOrderByIdDesc()) {
            if (!svc.visibleTo(who, c)) continue; // e.g. a new-customer coupon is not shown to someone who already ordered
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", c.code);
            m.put("title", title(c));
            m.put("label", label(c));
            m.put("description", c.description == null || c.description.isBlank() ? describe(c) : c.description);
            m.put("toyIds", c.toyIds == null ? "" : c.toyIds);
            out.add(m);
        }
        return out;
    }

    /** The "Apply" button: says how many rupees the coupon takes off this bag. */
    @PostMapping("/api/coupons/apply")
    public Map<String, Object> apply(@RequestHeader(value = "Authorization", required = false) String ah, @RequestBody ApplyRequest r) {
        AppUser u = auth.user(ah);
        if (r.items() == null || r.items().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your bag is empty");
        List<CouponService.Line> lines = new ArrayList<>();
        List<Offer> live = offers.live();
        int total = 0;
        for (var it : r.items()) {
            if (it.qty() < 1 || it.qty() > OrderController.MAX_PER_TOY) continue;
            Toy t = toys.findById(it.id()).filter(x -> x.active).orElse(null);
            if (t == null) continue;
            int unit = offers.priceFor(t, live);
            lines.add(new CouponService.Line(t, it.qty(), unit));
            total += unit * it.qty();
        }
        CouponService.Result res = svc.evaluate(u, r.code(), lines, total, settings.discountFor(total));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", res.coupon().code);
        m.put("discount", res.discount());
        m.put("description", res.coupon().description == null || res.coupon().description.isBlank() ? describe(res.coupon()) : res.coupon().description);
        return m;
    }

    // ---------- admin ----------

    @GetMapping("/api/admin/coupons")
    public List<Map<String, Object>> all(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Coupon c : repo.findAllByOrderByIdDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.id); m.put("code", c.code); m.put("description", c.description); m.put("type", c.type); m.put("value", c.value);
            m.put("minOrder", c.minOrder); m.put("minQty", c.minQty); m.put("maxDiscount", c.maxDiscount); m.put("newCustomersOnly", c.newCustomersOnly);
            m.put("oncePerCustomer", c.oncePerCustomer); m.put("usageLimit", c.usageLimit); m.put("toyIds", c.toyIds == null ? "" : c.toyIds);
            m.put("active", c.active); m.put("showPublic", c.showPublic); m.put("expiresAt", c.expiresAt == null ? "" : c.expiresAt.toString());
            m.put("used", orders.countByCouponCodeAndStatusNot(c.code, "CANCELLED"));
            out.add(m);
        }
        return out;
    }

    @PostMapping("/api/admin/coupons")
    @Transactional
    public Coupon create(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Map<String, Object> in) {
        auth.admin(h);
        Coupon c = new Coupon();
        fill(c, in);
        if (repo.findByCodeIgnoreCase(c.code).isPresent()) bad("A coupon with this code already exists");
        return repo.save(c);
    }

    @PutMapping("/api/admin/coupons/{id}")
    @Transactional
    public Coupon update(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody Map<String, Object> in) {
        auth.admin(h);
        Coupon c = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Coupon not found"));
        fill(c, in);
        repo.findByCodeIgnoreCase(c.code).filter(x -> !x.id.equals(c.id)).ifPresent(x -> bad("A coupon with this code already exists"));
        return repo.save(c);
    }

    @DeleteMapping("/api/admin/coupons/{id}")
    @Transactional
    public Map<String, Boolean> delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        repo.deleteById(id);
        return Map.of("deleted", true);
    }

    private void fill(Coupon c, Map<String, Object> in) {
        String code = str(in.get("code")).toUpperCase().replaceAll("[^A-Z0-9_-]", "");
        if (code.length() < 3 || code.length() > 30) bad("Coupon code needs 3 to 30 letters or numbers");
        c.code = code;
        c.description = trim(str(in.get("description")), 200);
        c.type = "PERCENT".equals(str(in.get("type"))) ? "PERCENT" : "FLAT";
        c.value = num(in.get("value"));
        if (c.value < 1) bad("Enter the discount amount");
        if ("PERCENT".equals(c.type) && c.value > 90) bad("Percentage can be at most 90");
        c.minOrder = Math.max(0, num(in.get("minOrder")));
        c.minQty = Math.max(0, num(in.get("minQty")));
        c.maxDiscount = Math.max(0, num(in.get("maxDiscount")));
        c.newCustomersOnly = bool(in.get("newCustomersOnly"));
        c.oncePerCustomer = !in.containsKey("oncePerCustomer") || bool(in.get("oncePerCustomer"));
        c.usageLimit = Math.max(0, num(in.get("usageLimit")));
        c.active = !in.containsKey("active") || bool(in.get("active"));
        c.showPublic = !in.containsKey("showPublic") || bool(in.get("showPublic"));
        String ids = str(in.get("toyIds")).replaceAll("[^0-9,]", "");
        c.toyIds = trim(ids, 1000);
        String exp = str(in.get("expiresAt"));
        if (exp.isBlank()) c.expiresAt = null;
        else {
            try { // an end date (yyyy-MM-dd) lasts until the end of that day, Indian time
                c.expiresAt = java.time.LocalDate.parse(exp.substring(0, Math.min(10, exp.length()))).plusDays(1)
                    .atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).toInstant();
            } catch (Exception e) { bad("Enter the expiry date as yyyy-MM-dd"); }
        }
    }

    /** Big heading on the coupon card, e.g. "10% OFF" or "₹100 OFF". */
    private static String title(Coupon c) { return ("PERCENT".equals(c.type) ? c.value + "%" : "₹" + c.value) + " OFF"; }

    /** Small condition shown on the right of the card, e.g. "ALL ORDERS", "BUY 3 OR MORE". */
    private static String label(Coupon c) {
        if (c.newCustomersOnly) return "NEW CUSTOMERS";
        if (c.minQty > 0) return "BUY " + c.minQty + " OR MORE";
        if (c.minOrder > 0) return "ORDERS ABOVE ₹" + String.format("%,d", c.minOrder);
        if (c.toyIds != null && !c.toyIds.isBlank()) return "SELECTED TOYS";
        return "ALL ORDERS";
    }

    private static String describe(Coupon c) {
        String off = "PERCENT".equals(c.type) ? c.value + "% off" : "Rs " + c.value + " off";
        return off + (c.newCustomersOnly ? " for new customers" : "") + (c.minQty > 0 ? " when you buy " + c.minQty + " or more toys" : "") + (c.minOrder > 0 ? " on orders above Rs " + c.minOrder : "");
    }
    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
    private static String trim(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }
    private static int num(Object o) { try { return o == null || String.valueOf(o).isBlank() ? 0 : (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0; } }
    private static boolean bool(Object o) { return o instanceof Boolean b ? b : "true".equalsIgnoreCase(str(o)); }
    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
