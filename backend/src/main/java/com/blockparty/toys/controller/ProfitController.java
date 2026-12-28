package com.blockparty.toys.controller;

import com.blockparty.toys.model.Expense;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.OrderCost;
import com.blockparty.toys.model.ReturnRequest;
import com.blockparty.toys.model.Setting;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.ExpenseRepository;
import com.blockparty.toys.repository.OrderCostRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReturnRequestRepository;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Profit report that works itself out from real orders.
 * Per-order costs (courier, packing, payment charges) are multiplied by the orders that were really sold.
 * Monthly costs (marketing, rent) are shared over the days in the report. Real expenses can also be added by hand.
 */
@RestController
public class ProfitController {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Set<String> SOLD = Set.of("PAID", "SHIPPED", "DELIVERED", "RETURNED");
    private static final Set<String> CATS = Set.of("MARKETING", "PACKAGING", "SHIPPING", "OTHER");

    /** Setting keys and their starting values. */
    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put("costCourierPerOrder", "0");   // rupees we pay the courier for one online order
        DEFAULTS.put("costPackagingPerOrder", "0"); // box, tape, filler, label for one online order
        DEFAULTS.put("gatewayFeePercent", "2");     // percent charged on online payments
        DEFAULTS.put("codFeePerOrder", "0");        // rupees the courier charges to collect cash
        DEFAULTS.put("marketingMonthly", "0");      // monthly ad budget
        DEFAULTS.put("otherMonthly", "0");          // rent, salary, tools, internet
        DEFAULTS.put("deductGst", "false");         // true when selling prices include GST that is paid to the government
    }

    private final OrderRepository orders;
    private final ToyRepository toys;
    private final SettingRepository settings;
    private final ExpenseRepository expenses;
    private final OrderCostRepository orderCosts;
    private final ReturnRequestRepository returnRepo;
    private final Auth auth;
    private final TransactionTemplate freshTx;   // its own short transaction, committed before we carry on
    private final Object costLock = new Object(); // one request at a time may create order costs

    public ProfitController(OrderRepository orders, ToyRepository toys, SettingRepository settings,
                            ExpenseRepository expenses, OrderCostRepository orderCosts, ReturnRequestRepository returnRepo, Auth auth,
                            PlatformTransactionManager txManager) {
        this.orderCosts = orderCosts;
        this.returnRepo = returnRepo;
        this.freshTx = new TransactionTemplate(txManager);
        this.freshTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.orders = orders;
        this.toys = toys;
        this.settings = settings;
        this.expenses = expenses;
        this.auth = auth;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    /** Courier cost by pincode: "411=40;40=70;1=95". The longest matching start of the pincode wins. */
    private List<int[]> courierRules() {
        List<int[]> out = new ArrayList<>();
        String v = settings.findById("courierRules").map(x -> x.val).orElse("");
        for (String part : v.split(";")) {
            String[] kv = part.split("=");
            if (kv.length != 2 || !kv[0].trim().matches("\\d{1,6}")) continue;
            try { out.add(new int[]{Integer.parseInt(kv[0].trim()), kv[0].trim().length(), Integer.parseInt(kv[1].trim())}); } catch (Exception ignored) {}
        }
        return out;
    }

    private int courierFor(String pincode) {
        String pin = pincode == null ? "" : pincode.trim();
        int best = -1, cost = (int) Math.round(num("costCourierPerOrder"));
        for (int[] r : courierRules()) {
            String p = String.format("%0" + r[1] + "d", r[0]);
            if (pin.startsWith(p) && r[1] > best) { best = r[1]; cost = r[2]; }
        }
        return cost;
    }

    private String raw(String key) { return settings.findById(key).map(s -> s.val).orElse(DEFAULTS.get(key)); }

    private double num(String key) {
        try { return Double.parseDouble(raw(key)); } catch (Exception e) { return Double.parseDouble(DEFAULTS.get(key)); }
    }

    private Map<String, Object> settingsView() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String k : DEFAULTS.keySet()) {
            if (k.equals("deductGst")) m.put(k, "true".equals(raw(k)));
            else m.put(k, num(k) == Math.rint(num(k)) ? (Object) (long) num(k) : (Object) num(k));
        }
        List<Map<String, Object>> rules = new ArrayList<>();
        for (int[] r : courierRules()) rules.add(Map.of("prefix", String.format("%0" + r[1] + "d", r[0]), "cost", r[2]));
        m.put("courierRules", rules);
        return m;
    }

    // ---------- settings ----------

    @GetMapping("/api/admin/profit-settings")
    public Map<String, Object> getSettings(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return settingsView();
    }

    @PutMapping("/api/admin/profit-settings")
    public Map<String, Object> saveSettings(@RequestHeader(value = "Authorization", required = false) String h,
                                            @RequestBody Map<String, Object> body) {
        auth.admin(h);
        if (body.get("courierRules") instanceof List<?> list) {
            StringBuilder sb = new StringBuilder();
            Set<String> seen = new HashSet<>();
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> m)) continue;
                String p = String.valueOf(m.get("prefix")).trim();
                int cost;
                try { cost = (int) Math.round(Double.parseDouble(String.valueOf(m.get("cost")))); } catch (Exception e) { cost = -1; }
                if (!p.matches("\\d{1,6}")) bad("Pincode start \"" + p + "\" must be 1 to 6 digits");
                if (cost < 0 || cost > 10000) bad("Courier cost for " + p + " must be between 0 and 10000");
                if (seen.add(p)) sb.append(p).append('=').append(cost).append(';');
            }
            settings.save(new Setting("courierRules", sb.toString()));
        }
        for (String k : DEFAULTS.keySet()) {
            if (!body.containsKey(k)) continue;
            Object v = body.get(k);
            if (k.equals("deductGst")) {
                settings.save(new Setting(k, String.valueOf(Boolean.TRUE.equals(v) || "true".equals(String.valueOf(v)))));
                continue;
            }
            double d;
            try { d = Double.parseDouble(String.valueOf(v)); } catch (Exception e) { d = -1; }
            if (d < 0 || d > 10_000_000) bad("Enter a valid amount for " + k);
            if (k.equals("gatewayFeePercent") && d > 20) bad("Payment charge must be between 0 and 20 percent");
            settings.save(new Setting(k, String.valueOf(d)));
        }
        return settingsView();
    }

    // ---------- costs saved with each order ----------

    /** The costs an order gets from the cost prices and settings of this moment. Nothing is saved here. */
    private OrderCost build(Order o, Map<Long, Toy> toyById) {
        OrderCost c = new OrderCost();
        c.orderId = o.id;
        for (Order.Line l : o.items) {
            Toy t = toyById.get(l.toyId);
            if (t == null || t.costPrice <= 0) c.missingCost++; else c.toyCost += t.costPrice * l.qty;
        }
        if (!"STORE".equalsIgnoreCase(o.channel)) {
            c.courier = o.freightCharge > 0 ? o.freightCharge : courierFor(o.pincode); // the real courier bill once the shipping API made the shipment
            c.packaging = (int) Math.round(num("costPackagingPerOrder"));
            c.paymentCharge = "COD".equalsIgnoreCase(o.paymentMethod)
                ? (o.codCharge > 0 ? o.codCharge : (int) Math.round(num("codFeePerOrder")))
                : (int) Math.round(o.total * num("gatewayFeePercent") / 100.0);
        }
        return c;
    }

    /** The saved costs of an order; if none are saved yet, the costs it would get now (not saved). */
    private OrderCost costOf(Order o, Map<Long, Toy> toyById, Map<String, OrderCost> saved) {
        OrderCost c = saved.get(o.id);
        if (c == null) return build(o, toyById);
        if (c.missingCost > 0) { // a toy had no cost price when the order was saved: use the cost price it has now
            OrderCost f = build(o, toyById);
            if (f.toyCost != c.toyCost || f.missingCost != c.missingCost) {
                OrderCost m = new OrderCost();
                m.orderId = c.orderId; m.courier = c.courier; m.packaging = c.packaging; m.paymentCharge = c.paymentCharge;
                m.otherCost = c.otherCost; m.actual = c.actual; m.toyCost = f.toyCost; m.missingCost = f.missingCost;
                return m;
            }
        }
        return c;
    }

    /**
     * Saves the costs of every sold order that has none yet. Several admin screens ask for profit at the same moment,
     * so only one request may do this at a time, and it commits before the caller reads anything.
     */
    private void ensureCosts() {
        synchronized (costLock) {
            freshTx.executeWithoutResult(st -> {
                Map<String, OrderCost> have = new HashMap<>();
                for (OrderCost c : orderCosts.findAll()) have.put(c.orderId, c);
                Map<Long, Toy> toyById = new HashMap<>();
                for (Toy t : toys.findAll()) toyById.put(t.id, t);
                for (Order o : orders.findAll()) {
                    if (o.status == null || !(SOLD.contains(o.status) || lostInPost(o))) continue;
                    OrderCost c = have.get(o.id);
                    if (c == null) { orderCosts.save(build(o, toyById)); continue; }
                    if (c.missingCost > 0) { // the owner has added a cost price since: fill it in
                        OrderCost f = build(o, toyById);
                        if (f.toyCost != c.toyCost || f.missingCost != c.missingCost) {
                            c.toyCost = f.toyCost;
                            c.missingCost = f.missingCost;
                            orderCosts.save(c);
                        }
                    }
                }
            });
        }
    }

    /** Takes the toy cost of every sold order again from the cost prices the products have now. */
    @PostMapping("/api/admin/profit/refresh-toy-costs")
    public Map<String, Object> refreshToyCosts(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        ensureCosts();
        int[] changed = {0};
        synchronized (costLock) {
            freshTx.executeWithoutResult(st -> {
                Map<Long, Toy> toyById = new HashMap<>();
                for (Toy t : toys.findAll()) toyById.put(t.id, t);
                Map<String, OrderCost> have = new HashMap<>();
                for (OrderCost c : orderCosts.findAll()) have.put(c.orderId, c);
                for (Order o : orders.findAll()) {
                    OrderCost c = have.get(o.id);
                    if (c == null) continue;
                    OrderCost f = build(o, toyById);
                    if (f.toyCost != c.toyCost || f.missingCost != c.missingCost) {
                        c.toyCost = f.toyCost;
                        c.missingCost = f.missingCost;
                        orderCosts.save(c);
                        changed[0]++;
                    }
                }
            });
        }
        return Map.of("updatedOrders", changed[0]);
    }

    private static long gstOf(Order o) {
        long g = 0;
        for (Order.Line l : o.items) if (l.gstRate > 0) g += Math.round((long) l.price * l.qty * l.gstRate / (100.0 + l.gstRate));
        return g;
    }

    /** Profit on one order, for the order screen. */
    @GetMapping("/api/admin/orders/{id}/profit")
    @Transactional(readOnly = true)
    public Map<String, Object> orderProfit(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        ensureCosts();
        Order o = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        Map<Long, Toy> toyById = new HashMap<>();
        for (Toy t : toys.findAll()) toyById.put(t.id, t);
        Map<String, OrderCost> saved = new HashMap<>();
        orderCosts.findById(id).ifPresent(c -> saved.put(id, c));
        boolean sold = o.status != null && SOLD.contains(o.status);
        OrderCost c = sold ? costOf(o, toyById, saved) : null;
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("counted", sold);
        if (c == null) return r;
        long items = 0;
        for (Order.Line l : o.items) items += (long) l.price * l.qty;
        long gst = "true".equals(raw("deductGst")) ? gstOf(o) : 0;
        r.put("sales", items);
        r.put("discount", o.discount);
        r.put("gst", gst);
        r.put("toyCost", c.toyCost);
        r.put("grossProfit", items - o.discount - gst - c.toyCost);
        r.put("delivery", o.delivery);
        r.put("courier", c.courier);
        r.put("packaging", c.packaging);
        r.put("paymentCharge", c.paymentCharge);
        r.put("otherCost", c.otherCost);
        r.put("actual", c.actual == 1);
        r.put("profit", items - o.discount - gst - c.toyCost + o.delivery - c.courier - c.packaging - c.paymentCharge - c.otherCost);
        r.put("missingCost", c.missingCost);
        return r;
    }

    // ---------- returns and orders cancelled after they were shipped ----------

    /** An order the customer never kept: shipped, then cancelled. We already paid for the courier and packing. */
    private static boolean lostInPost(Order o) {
        return "CANCELLED".equals(o.status) && o.shippedAt != null && o.cancelledAt != null;
    }

    /** One return or one lost shipment, with what it did to profit on that day. */
    private record Ev(LocalDate date, String order, String type, String detail, long refund, long recovered, long courier, long loss, String cond) {
        long impact() { return refund - recovered + courier + loss; }
        Map<String, Object> view() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", date.toString());
            m.put("order", order);
            m.put("type", type);
            m.put("detail", detail);
            m.put("refund", refund);
            m.put("toyCostRecovered", recovered);
            m.put("returnCourier", courier);
            m.put("lostCosts", loss);
            m.put("condition", cond);
            m.put("impact", impact());
            return m;
        }
    }

    private List<Ev> eventsOf(LocalDate start, LocalDate end, Map<Long, Toy> toyById, Map<String, OrderCost> saved) {
        List<Ev> out = new ArrayList<>();
        for (ReturnRequest r : returnRepo.findAll()) {
            if (!"COMPLETED".equals(r.status) || r.completedAt == null) continue;
            LocalDate d = r.completedAt.atZone(IST).toLocalDate();
            if (d.isBefore(start) || d.isAfter(end)) continue;
            StringBuilder sb = new StringBuilder();
            for (ReturnRequest.Item i : r.items) sb.append(sb.length() > 0 ? "; " : "").append(i.name).append(" x").append(i.qty);
            out.add(new Ev(d, r.orderId, "Return", sb.toString(), r.refundAmount, r.costRecovered, r.returnCourier, 0, r.itemCondition));
        }
        for (Order o : orders.findAll()) {
            if (!lostInPost(o)) continue;
            LocalDate d = o.cancelledAt.atZone(IST).toLocalDate();
            if (d.isBefore(start) || d.isAfter(end)) continue;
            OrderCost c = costOf(o, toyById, saved);
            out.add(new Ev(d, o.id, "Cancelled after shipping", "Courier, packing and payment charges already spent", 0, 0, 0, c.courier + c.packaging + c.paymentCharge + c.otherCost, null));
        }
        out.sort(Comparator.comparing(Ev::date).thenComparing(Ev::order));
        return out;
    }

    private static void apply(long[] row, Ev e) {
        row[RFND] += e.refund(); row[RREC] += e.recovered(); row[RCOUR] += e.courier(); row[RTO] += e.loss();
    }

    // ---------- the report ----------

    private static final int SALES = 0, DISC = 1, GST = 2, COGS = 3, DELIV = 4, COUR = 5, PACK = 6, PAY = 7, CNT = 8, ITEMS = 9, ORDO = 10, RFND = 11, RREC = 12, RCOUR = 13, RTO = 14, NCOL = 15;

    @GetMapping("/api/admin/profit")
    @Transactional(readOnly = true)
    public Map<String, Object> report(@RequestHeader(value = "Authorization", required = false) String h,
                                      @RequestParam(defaultValue = "30") int days,
                                      @RequestParam(required = false) String from,
                                      @RequestParam(required = false) String to) {
        auth.admin(h);
        ensureCosts();
        LocalDate end, start;
        try {
            end = to == null || to.isBlank() ? LocalDate.now(IST) : LocalDate.parse(to);
            start = from == null || from.isBlank() ? end.minusDays(Math.max(1, Math.min(days, 366)) - 1L) : LocalDate.parse(from);
        } catch (Exception e) { bad("Dates must look like 2026-12-31"); return null; }
        if (start.isAfter(end)) bad("The start date must be before the end date");
        long span = ChronoUnit.DAYS.between(start, end) + 1;
        if (span > 366) bad("Choose a period of up to one year");

        Map<Long, Toy> toyById = new HashMap<>();
        for (Toy t : toys.findAll()) toyById.put(t.id, t);
        Map<String, OrderCost> saved = new HashMap<>();
        for (OrderCost c : orderCosts.findAll()) saved.put(c.orderId, c);
        boolean deductGst = "true".equals(raw("deductGst"));

        Map<LocalDate, long[]> perDay = new TreeMap<>();
        Map<LocalDate, long[]> ledgerDay = new HashMap<>(); // [marketing, packaging, shipping, other]
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) perDay.put(d, new long[NCOL]);

        int missingCost = 0, shipped = 0;
        for (Order o : orders.findAll()) {
            if (o.status == null || !SOLD.contains(o.status)) continue;
            LocalDate d = o.createdAt.atZone(IST).toLocalDate();
            long[] row = perDay.get(d);
            if (row == null) continue;
            OrderCost c = costOf(o, toyById, saved);
            long items = 0, qty = 0;
            for (Order.Line l : o.items) { items += (long) l.price * l.qty; qty += l.qty; }
            row[CNT]++;
            row[ITEMS] += qty;
            row[SALES] += items;
            row[DISC] += o.discount;
            row[GST] += deductGst ? gstOf(o) : 0;
            row[COGS] += c.toyCost;
            row[DELIV] += o.delivery;
            row[COUR] += c.courier;
            row[PACK] += c.packaging;
            row[PAY] += c.paymentCharge;
            row[ORDO] += c.otherCost;
            missingCost += c.missingCost;
            if (!"STORE".equalsIgnoreCase(o.channel)) shipped++;
        }

        List<Ev> evs = eventsOf(start, end, toyById, saved);
        for (Ev e : evs) { long[] row = perDay.get(e.date()); if (row != null) apply(row, e); }

        Map<String, Long> ledger = new LinkedHashMap<>();
        for (String c : CATS) ledger.put(c, 0L);
        for (Expense e : expenses.findBySpentOnBetweenOrderBySpentOnDescIdDesc(start, end)) {
            ledger.merge(e.category, (long) e.amount, Long::sum);
            long[] l = ledgerDay.computeIfAbsent(e.spentOn, k -> new long[4]);
            l[switch (e.category) { case "MARKETING" -> 0; case "PACKAGING" -> 1; case "SHIPPING" -> 2; default -> 3; }] += e.amount;
        }
        long mDay = Math.round(num("marketingMonthly") / 30.0), oDay = Math.round(num("otherMonthly") / 30.0);

        long[] tot = new long[NCOL];
        long marketing = 0, other = 0, netProfit = 0, grossProfit = 0, netSales = 0;
        List<Map<String, Object>> dayRows = new ArrayList<>();
        for (Map.Entry<LocalDate, long[]> en : perDay.entrySet()) {
            long[] r = en.getValue();
            long[] l = ledgerDay.getOrDefault(en.getKey(), new long[4]);
            long dayNet = r[SALES] - r[DISC] - r[GST];
            long dayGross = dayNet - r[COGS];
            long dayCour = r[COUR] + l[2], dayPack = r[PACK] + l[1], dayMkt = mDay + l[0], dayOth = oDay + l[3];
            long dayProfit = dayGross + r[DELIV] - dayCour - dayPack - r[PAY] - r[ORDO] - (r[RFND] - r[RREC] + r[RCOUR] + r[RTO]) - dayMkt - dayOth;
            for (int i = 0; i < NCOL; i++) tot[i] += r[i];
            tot[COUR] += l[2]; tot[PACK] += l[1];
            marketing += dayMkt; other += dayOth; netProfit += dayProfit; grossProfit += dayGross; netSales += dayNet;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", en.getKey().toString());
            m.put("orders", r[CNT]);
            m.put("sales", r[SALES]);
            m.put("discount", r[DISC]);
            m.put("toyCost", r[COGS]);
            m.put("grossProfit", dayGross);
            m.put("deliveryCollected", r[DELIV]);
            m.put("courier", dayCour);
            m.put("packaging", dayPack);
            m.put("paymentCharges", r[PAY]);
            m.put("orderOther", r[ORDO]);
            m.put("refunds", r[RFND]);
            m.put("toyCostRecovered", r[RREC]);
            m.put("returnCourier", r[RCOUR]);
            m.put("cancelledLoss", r[RTO]);
            m.put("marketing", dayMkt);
            m.put("other", dayOth);
            m.put("netProfit", dayProfit);
            dayRows.add(m);
        }
        Collections.reverse(dayRows); // newest day first

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("from", start.toString());
        r.put("to", end.toString());
        r.put("days", span);
        r.put("orders", tot[CNT]);
        r.put("shippedOrders", shipped);
        r.put("itemsSold", tot[ITEMS]);
        r.put("sales", tot[SALES]);
        r.put("discount", tot[DISC]);
        r.put("gst", tot[GST]);
        r.put("deductGst", deductGst);
        r.put("netSales", netSales);
        r.put("toyCost", tot[COGS]);
        r.put("grossProfit", grossProfit);
        r.put("grossMargin", netSales > 0 ? Math.round(grossProfit * 1000.0 / netSales) / 10.0 : 0);
        r.put("deliveryCollected", tot[DELIV]);
        r.put("courier", tot[COUR]);
        r.put("packaging", tot[PACK]);
        r.put("paymentCharges", tot[PAY]);
        r.put("orderOther", tot[ORDO]);
        r.put("refunds", tot[RFND]);
        r.put("toyCostRecovered", tot[RREC]);
        r.put("returnCourier", tot[RCOUR]);
        r.put("cancelledLoss", tot[RTO]);
        List<Map<String, Object>> evViews = new ArrayList<>();
        for (Ev e : evs) evViews.add(e.view());
        r.put("events", evViews);
        r.put("marketing", marketing);
        r.put("other", other);
        r.put("ledger", ledger);
        r.put("netProfit", netProfit);
        r.put("netMargin", netSales + tot[DELIV] > 0 ? Math.round(netProfit * 1000.0 / (netSales + tot[DELIV])) / 10.0 : 0);
        r.put("profitPerOrder", tot[CNT] > 0 ? netProfit / tot[CNT] : 0);
        r.put("linesWithoutCost", missingCost);
        r.put("daily", dayRows);
        return r;
    }

    // ---------- profit by day, month or year (for the Excel download) ----------

    @GetMapping("/api/admin/profit-series")
    @Transactional(readOnly = true)
    public Map<String, Object> series(@RequestHeader(value = "Authorization", required = false) String h,
                                      @RequestParam(defaultValue = "month") String group,
                                      @RequestParam(required = false) String from,
                                      @RequestParam(required = false) String to) {
        auth.admin(h);
        ensureCosts();
        if (!Set.of("day", "month", "year").contains(group)) bad("Group by day, month or year");
        Map<Long, Toy> toyById = new HashMap<>();
        for (Toy t : toys.findAll()) toyById.put(t.id, t);
        Map<String, OrderCost> saved = new HashMap<>();
        for (OrderCost c : orderCosts.findAll()) saved.put(c.orderId, c);
        List<Order> sold = new ArrayList<>();
        for (Order o : orders.findAll()) if (o.status != null && SOLD.contains(o.status)) sold.add(o);

        LocalDate end, start;
        try {
            end = to == null || to.isBlank() ? LocalDate.now(IST) : LocalDate.parse(to);
            if (from == null || from.isBlank()) {
                start = end;
                for (Order o : sold) { LocalDate d = o.createdAt.atZone(IST).toLocalDate(); if (d.isBefore(start)) start = d; }
            } else start = LocalDate.parse(from);
        } catch (Exception e) { bad("Dates must look like 2026-12-31"); return null; }
        if (start.isAfter(end)) bad("The start date must be before the end date");
        if (ChronoUnit.DAYS.between(start, end) > 7300) bad("Choose a period of up to 20 years");

        boolean deductGst = "true".equals(raw("deductGst"));
        Map<LocalDate, long[]> perDay = new HashMap<>();
        List<Map<String, Object>> orderRows = new ArrayList<>();
        sold.sort(Comparator.comparing((Order o) -> o.createdAt));
        for (Order o : sold) {
            LocalDate d = o.createdAt.atZone(IST).toLocalDate();
            if (d.isBefore(start) || d.isAfter(end)) continue;
            OrderCost c = costOf(o, toyById, saved);
            long[] row = perDay.computeIfAbsent(d, k -> new long[NCOL]);
            long items = 0, qty = 0;
            for (Order.Line l : o.items) { items += (long) l.price * l.qty; qty += l.qty; }
            row[CNT]++; row[ITEMS] += qty; row[SALES] += items; row[DISC] += o.discount;
            row[GST] += deductGst ? gstOf(o) : 0;
            row[COGS] += c.toyCost; row[DELIV] += o.delivery; row[COUR] += c.courier; row[PACK] += c.packaging;
            row[PAY] += c.paymentCharge; row[ORDO] += c.otherCost;
            orderRows.add(orderRow(o, c));
        }
        List<Ev> evs = eventsOf(start, end, toyById, saved);
        for (Ev e : evs) apply(perDay.computeIfAbsent(e.date(), k -> new long[NCOL]), e);
        Map<LocalDate, long[]> ledgerDay = new HashMap<>(); // [marketing, packaging, shipping, other]
        for (Expense e : expenses.findBySpentOnBetweenOrderBySpentOnDescIdDesc(start, end)) {
            long[] l = ledgerDay.computeIfAbsent(e.spentOn, k -> new long[4]);
            l[switch (e.category) { case "MARKETING" -> 0; case "PACKAGING" -> 1; case "SHIPPING" -> 2; default -> 3; }] += e.amount;
        }
        long mDay = Math.round(num("marketingMonthly") / 30.0), oDay = Math.round(num("otherMonthly") / 30.0);

        final int MKT = NCOL, OTH = NCOL + 1, WIDTH = NCOL + 2;
        Map<String, long[]> buckets = new LinkedHashMap<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            String key = group.equals("day") ? d.toString() : group.equals("month") ? d.toString().substring(0, 7) : d.toString().substring(0, 4);
            long[] b = buckets.computeIfAbsent(key, k -> new long[WIDTH]);
            long[] r = perDay.get(d);
            long[] l = ledgerDay.getOrDefault(d, new long[4]);
            if (r != null) for (int i = 0; i < NCOL; i++) b[i] += r[i];
            b[COUR] += l[2]; b[PACK] += l[1];
            b[MKT] += mDay + l[0]; b[OTH] += oDay + l[3];
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, long[]> en : buckets.entrySet()) {
            long[] b = en.getValue();
            long net = b[SALES] - b[DISC] - b[GST], gross = net - b[COGS];
            long profit = gross + b[DELIV] - b[COUR] - b[PACK] - b[PAY] - b[ORDO] - (b[RFND] - b[RREC] + b[RCOUR] + b[RTO]) - b[MKT] - b[OTH];
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", en.getKey());
            m.put("orders", b[CNT]);
            m.put("itemsSold", b[ITEMS]);
            m.put("sales", b[SALES]);
            m.put("discount", b[DISC]);
            m.put("gst", b[GST]);
            m.put("netSales", net);
            m.put("toyCost", b[COGS]);
            m.put("grossProfit", gross);
            m.put("deliveryCollected", b[DELIV]);
            m.put("courier", b[COUR]);
            m.put("packaging", b[PACK]);
            m.put("paymentCharges", b[PAY]);
            m.put("orderOther", b[ORDO]);
            m.put("refunds", b[RFND]);
            m.put("toyCostRecovered", b[RREC]);
            m.put("returnCourier", b[RCOUR]);
            m.put("cancelledLoss", b[RTO]);
            m.put("marketing", b[MKT]);
            m.put("other", b[OTH]);
            m.put("netProfit", profit);
            rows.add(m);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("group", group);
        r.put("from", start.toString());
        r.put("to", end.toString());
        r.put("deductGst", deductGst);
        r.put("rows", rows);
        r.put("orders", orderRows);
        List<Map<String, Object>> evViews = new ArrayList<>();
        for (Ev e : evs) evViews.add(e.view());
        r.put("events", evViews);
        return r;
    }

    // ---------- orders of one day, with the costs of each ----------

    private Map<String, Object> orderRow(Order o, OrderCost c) {
        long items = 0, qty = 0;
        for (Order.Line l : o.items) { items += (long) l.price * l.qty; qty += l.qty; }
        long gst = "true".equals(raw("deductGst")) ? gstOf(o) : 0;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.id);
        m.put("date", o.createdAt.atZone(IST).toLocalDate().toString());
        m.put("time", o.createdAt.atZone(IST).toLocalTime().withSecond(0).withNano(0).toString());
        m.put("name", o.name);
        m.put("city", o.city);
        m.put("pincode", o.pincode);
        m.put("channel", "STORE".equalsIgnoreCase(o.channel) ? "STORE" : "ONLINE");
        m.put("status", o.status);
        m.put("payment", o.paymentMethod);
        m.put("items", qty);
        m.put("sales", items);
        m.put("discount", o.discount);
        m.put("toyCost", c.toyCost);
        m.put("delivery", o.delivery);
        m.put("courier", c.courier);
        m.put("packaging", c.packaging);
        m.put("paymentCharge", c.paymentCharge);
        m.put("otherCost", c.otherCost);
        m.put("actual", c.actual == 1);
        m.put("missingCost", c.missingCost);
        m.put("profit", items - o.discount - gst - c.toyCost + o.delivery - c.courier - c.packaging - c.paymentCharge - c.otherCost);
        return m;
    }

    @GetMapping("/api/admin/profit-orders")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> ordersOfDay(@RequestHeader(value = "Authorization", required = false) String h, @RequestParam String date) {
        auth.admin(h);
        ensureCosts();
        LocalDate day;
        try { day = LocalDate.parse(date); } catch (Exception e) { bad("Date must look like 2026-12-31"); return null; }
        Map<Long, Toy> toyById = new HashMap<>();
        for (Toy t : toys.findAll()) toyById.put(t.id, t);
        Map<String, OrderCost> saved = new HashMap<>();
        for (OrderCost c : orderCosts.findAll()) saved.put(c.orderId, c);
        List<Order> list = new ArrayList<>();
        for (Order o : orders.findAll())
            if (o.status != null && SOLD.contains(o.status) && o.createdAt.atZone(IST).toLocalDate().equals(day)) list.add(o);
        list.sort(Comparator.comparing((Order o) -> o.createdAt));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Order o : list) out.add(orderRow(o, costOf(o, toyById, saved)));
        return out;
    }

    public record CostsIn(Integer courier, Integer packaging, Integer paymentCharge, Integer otherCost) {}

    /** The owner types the real costs of one order, for example the courier bill. */
    @PutMapping("/api/admin/orders/{id}/costs")
    public Map<String, Object> setCosts(@RequestHeader(value = "Authorization", required = false) String h,
                                        @PathVariable String id, @RequestBody CostsIn in) {
        auth.admin(h);
        for (Integer v : new Integer[]{in.courier(), in.packaging(), in.paymentCharge(), in.otherCost()})
            if (v == null || v < 0 || v > 100000) bad("Each cost must be between 0 and 100000 rupees");
        ensureCosts();
        return freshTx.execute(st -> {
            Order o = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
            OrderCost c = orderCosts.findById(id).orElseGet(() -> {
                Map<Long, Toy> toyById = new HashMap<>();
                for (Toy t : toys.findAll()) toyById.put(t.id, t);
                return build(o, toyById);
            });
            c.courier = in.courier();
            c.packaging = in.packaging();
            c.paymentCharge = in.paymentCharge();
            c.otherCost = in.otherCost();
            c.actual = 1;
            orderCosts.save(c);
            return orderRow(o, c);
        });
    }

    // ---------- expenses added by hand ----------

    public record NewExpense(String date, String category, Integer amount, String note) {}

    @GetMapping("/api/admin/expenses")
    public List<Map<String, Object>> list(@RequestHeader(value = "Authorization", required = false) String h,
                                          @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        auth.admin(h);
        LocalDate end, start;
        try {
            end = to == null || to.isBlank() ? LocalDate.now(IST) : LocalDate.parse(to);
            start = from == null || from.isBlank() ? end.minusDays(89) : LocalDate.parse(from);
        } catch (Exception e) { bad("Dates must look like 2026-12-31"); return null; }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Expense e : expenses.findBySpentOnBetweenOrderBySpentOnDescIdDesc(start, end))
            out.add(Map.of("id", e.id, "date", e.spentOn.toString(), "category", e.category, "amount", e.amount, "note", e.note == null ? "" : e.note));
        return out;
    }

    @PostMapping("/api/admin/expenses")
    public Map<String, Object> add(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody NewExpense in) {
        auth.admin(h);
        String cat = in.category() == null ? "" : in.category().trim().toUpperCase();
        if (!CATS.contains(cat)) bad("Choose a type of expense");
        if (in.amount() == null || in.amount() < 1 || in.amount() > 10_000_000) bad("Enter an amount in rupees");
        LocalDate d;
        try { d = LocalDate.parse(in.date()); } catch (Exception e) { bad("Choose the date of the expense"); return null; }
        if (d.isAfter(LocalDate.now(IST).plusDays(1))) bad("The date cannot be in the future");
        Expense e = new Expense();
        e.spentOn = d;
        e.category = cat;
        e.amount = in.amount();
        e.note = in.note() == null ? "" : in.note().trim().substring(0, Math.min(200, in.note().trim().length()));
        expenses.save(e);
        return Map.of("id", e.id);
    }

    @DeleteMapping("/api/admin/expenses/{id}")
    public Map<String, Object> remove(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        expenses.deleteById(id);
        return Map.of("ok", true);
    }
}
