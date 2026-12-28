package com.blockparty.toys.controller;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Setting;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.EnquiryRepository;
import com.blockparty.toys.repository.OrderCostRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Admin extras: dashboard numbers and profit report, toy cost prices, order tracking numbers,
 * the home page offer countdown, and the sitemap that helps Google find the toys.
 */
@RestController
public class AdminExtrasController {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    /** Orders that count as sales. */
    private static final Set<String> SOLD = Set.of("PAID", "SHIPPED", "DELIVERED");

    private final OrderRepository orders;
    private final ToyRepository toys;
    private final EnquiryRepository enquiries;
    private final SettingRepository settings;
    private final Auth auth;
    private final OrderCostRepository orderCosts;
    @Value("${app.base-url}") private String baseUrl;

    public AdminExtrasController(OrderRepository orders, ToyRepository toys, EnquiryRepository enquiries,
                                 SettingRepository settings, Auth auth, OrderCostRepository orderCosts) {
        this.orderCosts = orderCosts;
        this.orders = orders;
        this.toys = toys;
        this.enquiries = enquiries;
        this.settings = settings;
        this.auth = auth;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    private static LocalDate day(Instant i) { return i.atZone(IST).toLocalDate(); }

    // ---------- dashboard ----------

    @GetMapping("/api/admin/stats")
    @Transactional(readOnly = true)
    public Map<String, Object> stats(@RequestHeader(value = "Authorization", required = false) String h,
                                     @RequestParam(defaultValue = "30") int days) {
        auth.admin(h);
        if (days < 1) days = 1;
        if (days > 365) days = 365;
        LocalDate today = LocalDate.now(IST);
        LocalDate from = today.minusDays(days - 1L);

        Map<Long, Toy> toyById = new HashMap<>();
        for (Toy t : toys.findAll()) toyById.put(t.id, t);

        Map<LocalDate, long[]> perDay = new TreeMap<>(); // [revenue, orders]
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) perDay.put(d, new long[2]);
        Map<String, long[]> perToy = new HashMap<>();      // name -> [qty, revenue, cost]
        Map<String, Long> perCategory = new HashMap<>();
        Map<String, Long> perCategoryQty = new HashMap<>();
        Map<String, Integer> payment = new LinkedHashMap<>();
        payment.put("COD", 0);
        payment.put("ONLINE", 0);

        long revenue = 0, itemsSold = 0, itemsRevenue = 0, discount = 0, cost = 0, deliveryCollected = 0;
        int count = 0, missingCost = 0, toShip = 0, paymentPending = 0;

        for (Order o : orders.findAll()) {
            if ("PLACED".equals(o.status) || "PAID".equals(o.status)) toShip++;
            if ("PAYMENT_PENDING".equals(o.status)) paymentPending++;
            if (o.status == null || !SOLD.contains(o.status)) continue;
            LocalDate d = day(o.createdAt);
            if (d.isBefore(from) || d.isAfter(today)) continue;
            count++;
            revenue += o.total;
            deliveryCollected += o.delivery;
            discount += o.discount;
            long[] row = perDay.get(d);
            if (row != null) { row[0] += o.total; row[1]++; }
            String pm = "COD".equalsIgnoreCase(o.paymentMethod) ? "COD" : "ONLINE";
            payment.merge(pm, 1, Integer::sum);
            for (Order.Line l : o.items) {
                long lineRev = (long) l.price * l.qty;
                itemsSold += l.qty;
                itemsRevenue += lineRev;
                long[] tt = perToy.computeIfAbsent(l.name, k -> new long[3]);
                tt[0] += l.qty;
                tt[1] += lineRev;
                Toy t = toyById.get(l.toyId);
                String cat = t == null || t.category == null ? "Other" : t.category;
                perCategory.merge(cat, lineRev, Long::sum);
                perCategoryQty.merge(cat, (long) l.qty, Long::sum);
                if (t == null || t.costPrice <= 0) missingCost++;
                else { cost += (long) t.costPrice * l.qty; tt[2] += (long) t.costPrice * l.qty; }
            }
        }

        List<Map<String, Object>> byDay = new ArrayList<>();
        perDay.forEach((d, v) -> byDay.add(Map.<String, Object>of("date", d.toString(), "revenue", v[0], "orders", v[1])));

        List<Map<String, Object>> topToys = perToy.entrySet().stream()
            .sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1])).limit(5)
            .map(e -> Map.<String, Object>of("name", e.getKey(), "qty", e.getValue()[0], "revenue", e.getValue()[1],
                "cost", e.getValue()[2], "profit", e.getValue()[1] - e.getValue()[2])).toList();
        List<Map<String, Object>> topCategories = perCategory.entrySet().stream()
            .sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(10)
            .map(e -> Map.<String, Object>of("category", e.getKey(), "revenue", e.getValue(), "qty", perCategoryQty.getOrDefault(e.getKey(), 0L))).toList();

        long newEnquiries = enquiries.findAll().stream().filter(e -> e.status == null || "NEW".equals(e.status)).count();
        long lowStock = 0, outOfStock = 0;
        for (Toy t : toyById.values()) {
            if (!t.active) continue;
            if (t.stock <= 0) outOfStock++; else if (t.stock <= 5) lowStock++;
        }

        // Profit: we buy and sell everything ourselves, so profit = sales - discounts - what the toys cost us.
        long grossProfit = itemsRevenue - discount - cost;
        Map<String, Object> profit = new LinkedHashMap<>();
        profit.put("itemsRevenue", itemsRevenue);
        profit.put("discount", discount);
        profit.put("toyCost", cost);
        profit.put("grossProfit", grossProfit);
        profit.put("marginPercent", itemsRevenue - discount > 0 ? Math.round(grossProfit * 1000.0 / (itemsRevenue - discount)) / 10.0 : 0);
        profit.put("deliveryCollected", deliveryCollected);
        profit.put("linesWithoutCost", missingCost);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("days", days);
        res.put("revenue", revenue);
        res.put("orders", count);
        res.put("itemsSold", itemsSold);
        res.put("averageOrder", count == 0 ? 0 : revenue / count);
        res.put("byDay", byDay);
        res.put("topToys", topToys);
        res.put("topCategories", topCategories);
        res.put("payment", payment);
        res.put("actions", Map.of("toShip", toShip, "paymentPending", paymentPending, "newEnquiries", newEnquiries,
                                  "lowStock", lowStock, "outOfStock", outOfStock));
        res.put("profit", profit);
        return res;
    }

    /** Cost prices (what we paid for each toy) are kept out of the public toy list, so the admin form reads them here. */
    @GetMapping("/api/admin/toy-costs")
    public Map<Long, Integer> costs(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        Map<Long, Integer> m = new HashMap<>();
        for (Toy t : toys.findAll()) m.put(t.id, t.costPrice);
        return m;
    }

    // ---------- order tracking ----------

    @PutMapping("/api/admin/orders/{id}/tracking")
    @Transactional
    public Map<String, String> tracking(@RequestHeader(value = "Authorization", required = false) String h,
                                        @PathVariable String id, @RequestBody Map<String, String> body) {
        auth.admin(h);
        Order o = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (o.shipmentId != null) bad("This order is booked through Shiprocket. Cancel that shipment first if you want to enter a courier by hand.");
        String t = body.getOrDefault("trackingNo", "").trim();
        if (t.length() > 60) bad("The tracking number is too long");
        String c = body.getOrDefault("courierName", "").trim();
        if (c.length() > 80) bad("The courier name is too long");
        String u = body.getOrDefault("trackUrl", "").trim();
        if (u.length() > 300) bad("The tracking link is too long");
        if (!u.isEmpty() && !u.matches("(?i)^https?://\\S+$")) bad("The tracking link must start with http:// or https://");
        o.trackingNo = t.isEmpty() ? null : t;
        o.courierName = c.isEmpty() ? null : c;
        o.trackUrl = u.isEmpty() ? null : u;
        // What the courier charged us for this parcel (our cost, not the customer's delivery fee). Empty or 0 = leave the estimate as it is.
        String cc = body.getOrDefault("courierCharge", "").trim();
        if (!cc.isEmpty()) {
            int charge;
            try { charge = (int) Math.round(Double.parseDouble(cc)); } catch (NumberFormatException e) { charge = -1; }
            if (charge < 0 || charge > 100_000) bad("The courier charge must be a number between 0 and 100000");
            if (charge > 0) {
                o.freightCharge = charge;
                orderCosts.findById(o.id).ifPresent(oc -> { if (oc.actual == 0) { oc.courier = o.freightCharge; orderCosts.save(oc); } });
            }
        }
        return Map.of("trackingNo", t);
    }

    // ---------- home page offer countdown ----------

    private String setting(String key) { return settings.findById(key).map(s -> s.val).orElse(""); }

    private Map<String, Object> offerView() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", setting("offerTitle"));
        m.put("endsAt", setting("offerEndsAt")); // ISO time, empty = no offer
        return m;
    }

    /** The offer shown on the home page. Empty or already finished means the shop hides the countdown. */
    @GetMapping("/api/offer")
    public Map<String, Object> offer() {
        Map<String, Object> m = offerView();
        try {
            String e = (String) m.get("endsAt");
            if (!e.isEmpty() && Instant.parse(e).isBefore(Instant.now())) m.put("endsAt", "");
        } catch (java.time.format.DateTimeParseException ex) { m.put("endsAt", ""); }
        return m;
    }

    @PutMapping("/api/admin/offer")
    public Map<String, Object> saveOffer(@RequestHeader(value = "Authorization", required = false) String h,
                                         @RequestBody Map<String, String> body) {
        auth.admin(h);
        String title = body.getOrDefault("title", "").trim();
        String ends = body.getOrDefault("endsAt", "").trim();
        if (title.length() > 80) bad("The offer title must be 80 characters or less");
        if (!ends.isEmpty()) {
            try {
                if (Instant.parse(ends).isBefore(Instant.now())) bad("The offer end time must be in the future");
            } catch (java.time.format.DateTimeParseException ex) { bad("Choose a valid end date and time"); }
        }
        settings.save(new Setting("offerTitle", title));
        settings.save(new Setting("offerEndsAt", ends));
        return offerView();
    }

    // ---------- sitemap for Google ----------

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String p : List.of("/", "/shop", "/offers", "/about", "/contact", "/bulk-enquiry", "/shipping-policy", "/returns-refunds", "/cancellation-policy", "/privacy-policy", "/terms"))
            b.append("<url><loc>").append(base).append(p).append("</loc></url>\n");
        for (Toy t : toys.findByActiveTrueOrderByIdAsc())
            b.append("<url><loc>").append(base).append("/toy/").append(t.id).append("</loc></url>\n");
        b.append("</urlset>");
        return ResponseEntity.ok(b.toString());
    }
}
