package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.ReturnRequest;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReturnRequestRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.StockService;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Returns, the way big shops do it: the customer asks from My Orders (within 7 days of delivery),
 * we approve or reject, and when the toys are back we record the condition and the refund.
 */
@RestController
public class ReturnController {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Map<String, String> REASONS = new LinkedHashMap<>();
    static {
        REASONS.put("DAMAGED", "Damaged or broken");
        REASONS.put("DEFECTIVE", "Not working or defective");
        REASONS.put("WRONG_ITEM", "Wrong item received");
        REASONS.put("MISSING", "Missing parts or items");
        REASONS.put("NOT_AS_DESCRIBED", "Not as described");
        REASONS.put("OTHER", "Other reason");
    }
    private static final Set<String> OPEN = Set.of("REQUESTED", "APPROVED");
    private static final Set<String> COUNTED = Set.of("REQUESTED", "APPROVED", "COMPLETED");

    private final ReturnRequestRepository returns;
    private final OrderRepository orders;
    private final ToyRepository toys;
    private final StockService stockSvc;
    private final Auth auth;
    private final SettingsController settings;

    public ReturnController(ReturnRequestRepository returns, OrderRepository orders, ToyRepository toys, StockService stockSvc, Auth auth, SettingsController settings) {
        this.settings = settings;
        this.returns = returns;
        this.orders = orders;
        this.toys = toys;
        this.stockSvc = stockSvc;
        this.auth = auth;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    private int returnedQty(String orderId, Long toyId) {
        int n = 0;
        for (ReturnRequest r : returns.findByOrderId(orderId))
            if (COUNTED.contains(r.status)) for (ReturnRequest.Item i : r.items) if (Objects.equals(i.toyId, toyId)) n += i.qty;
        return n;
    }

    private boolean hasOpen(String orderId) {
        for (ReturnRequest r : returns.findByOrderId(orderId)) if (OPEN.contains(r.status)) return true;
        return false;
    }

    /** Value of the toys being returned, after their share of the order discount. */
    private static int suggested(Order o, List<ReturnRequest.Item> items) {
        long all = 0, part = 0;
        for (Order.Line l : o.items) all += (long) l.price * l.qty;
        for (ReturnRequest.Item i : items) part += (long) i.price * i.qty;
        long off = all > 0 ? Math.round(o.discount * (double) part / all) : 0;
        return (int) Math.max(0, part - off);
    }

    private Map<String, Object> view(ReturnRequest r, Order o, boolean forAdmin) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id);
        m.put("orderId", r.orderId);
        m.put("status", r.status);
        m.put("reason", r.reason);
        m.put("reasonLabel", REASONS.getOrDefault(r.reason, r.reason));
        m.put("note", r.note == null ? "" : r.note);
        m.put("adminNote", r.adminNote == null ? "" : r.adminNote);
        m.put("itemCondition", r.itemCondition);
        m.put("suggestedRefund", r.suggestedRefund);
        m.put("refundAmount", r.refundAmount);
        m.put("returnCourier", r.returnCourier);
        m.put("createdAt", r.createdAt.toString());
        m.put("decidedAt", r.decidedAt == null ? null : r.decidedAt.toString());
        m.put("completedAt", r.completedAt == null ? null : r.completedAt.toString());
        List<Map<String, Object>> items = new ArrayList<>();
        for (ReturnRequest.Item i : r.items) items.add(Map.of("toyId", i.toyId, "name", i.name, "price", i.price, "qty", i.qty));
        m.put("items", items);
        if (forAdmin && o != null) {
            m.put("customer", o.name);
            m.put("phone", o.phone);
            m.put("city", o.city);
            m.put("orderTotal", o.total);
            m.put("paymentMethod", o.paymentMethod);
        }
        return m;
    }

    // ---------- customer ----------

    /** What the customer can return from one order right now (empty when nothing can be returned). */
    private Map<String, Object> eligibility(Order o) {
        if (!"DELIVERED".equals(o.status)) return null;
        Instant from = o.deliveredAt != null ? o.deliveredAt : o.createdAt;
        LocalDate until = from.atZone(IST).toLocalDate().plusDays(settings.replacementDays());
        if (LocalDate.now(IST).isAfter(until)) return null;
        if (hasOpen(o.id)) return null;
        List<Map<String, Object>> lines = new ArrayList<>();
        for (Order.Line l : o.items) {
            int left = l.qty - returnedQty(o.id, l.toyId);
            if (left > 0) lines.add(Map.of("toyId", l.toyId, "name", l.name, "price", l.price, "qty", l.qty, "returnable", left));
        }
        if (lines.isEmpty()) return null;
        return Map.of("until", until.toString(), "lines", lines);
    }

    @GetMapping("/api/returns/mine")
    public Map<String, Object> mine(@RequestHeader(value = "Authorization", required = false) String ah) {
        AppUser u = auth.user(ah);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("windowDays", settings.replacementDays());
        List<Map<String, String>> reasons = new ArrayList<>();
        REASONS.forEach((k, v) -> reasons.add(Map.of("code", k, "label", v)));
        res.put("reasons", reasons);
        List<Map<String, Object>> list = new ArrayList<>();
        for (ReturnRequest r : returns.findByUserIdOrderByCreatedAtDesc(u.id)) list.add(view(r, null, false));
        res.put("returns", list);
        Map<String, Object> elig = new LinkedHashMap<>();
        for (Order o : orders.findByUserIdOrderByCreatedAtDesc(u.id)) {
            Map<String, Object> e = eligibility(o);
            if (e != null) elig.put(o.id, e);
        }
        res.put("eligible", elig);
        return res;
    }

    public record ItemIn(Long toyId, Integer qty) {}
    public record NewReturn(String orderId, String reason, String note, List<ItemIn> items) {}

    private ReturnRequest build(Order o, NewReturn in) {
        if (in.reason() == null || !REASONS.containsKey(in.reason())) bad("Choose a reason for the return");
        if (in.items() == null || in.items().isEmpty()) bad("Choose the toys you want to return");
        String note = in.note() == null ? "" : in.note().trim();
        if (note.length() > 300) bad("Please keep the note under 300 characters");
        ReturnRequest r = new ReturnRequest();
        r.orderId = o.id;
        r.userId = o.userId;
        r.reason = in.reason();
        r.note = note;
        Set<Long> seen = new HashSet<>();
        for (ItemIn it : in.items()) {
            if (it.toyId() == null || it.qty() == null || it.qty() < 1) continue;
            if (!seen.add(it.toyId())) bad("Each toy can be listed once");
            Order.Line line = null;
            for (Order.Line l : o.items) if (Objects.equals(l.toyId, it.toyId())) line = l;
            if (line == null) bad("One of the toys is not in this order");
            if (it.qty() > line.qty - returnedQty(o.id, line.toyId)) bad("You can return at most " + (line.qty - returnedQty(o.id, line.toyId)) + " of " + line.name);
            ReturnRequest.Item i = new ReturnRequest.Item();
            i.toyId = line.toyId; i.name = line.name; i.price = line.price; i.qty = it.qty();
            r.items.add(i);
        }
        if (r.items.isEmpty()) bad("Choose the toys you want to return");
        r.suggestedRefund = suggested(o, r.items);
        return r;
    }

    @PostMapping("/api/returns")
    @Transactional
    public Map<String, Object> request(@RequestHeader(value = "Authorization", required = false) String ah, @RequestBody NewReturn in) {
        AppUser u = auth.user(ah);
        Order o = orders.findById(String.valueOf(in.orderId())).filter(x -> u.id.equals(x.userId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (eligibility(o) == null) bad("This order cannot be returned. Returns are accepted for " + settings.replacementDays() + " days after delivery. Please contact us if you need help.");
        ReturnRequest r = build(o, in);
        returns.save(r);
        return view(r, o, false);
    }

    @PostMapping("/api/returns/{id}/withdraw")
    @Transactional
    public Map<String, Object> withdraw(@RequestHeader(value = "Authorization", required = false) String ah, @PathVariable Long id) {
        AppUser u = auth.user(ah);
        ReturnRequest r = returns.findById(id).filter(x -> u.id.equals(x.userId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Return not found"));
        if (!"REQUESTED".equals(r.status)) bad("This return can no longer be withdrawn. Please contact us.");
        r.status = "WITHDRAWN";
        r.decidedAt = Instant.now();
        return view(r, null, false);
    }

    // ---------- admin ----------

    @GetMapping("/api/admin/returns")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> all(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        List<Map<String, Object>> out = new ArrayList<>();
        for (ReturnRequest r : returns.findAllByOrderByCreatedAtDesc()) out.add(view(r, orders.findById(r.orderId).orElse(null), true));
        return out;
    }

    public record Decision(Boolean approve, String adminNote) {}

    @PutMapping("/api/admin/returns/{id}/decision")
    @Transactional
    public Map<String, Object> decide(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody Decision in) {
        auth.admin(h);
        ReturnRequest r = returns.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Return not found"));
        if (!"REQUESTED".equals(r.status)) bad("This return has already been decided");
        String note = in.adminNote() == null ? "" : in.adminNote().trim();
        if (note.length() > 300) bad("Please keep the note under 300 characters");
        if (!Boolean.TRUE.equals(in.approve()) && note.isEmpty()) bad("Write the reason for rejecting, so the customer knows why");
        r.status = Boolean.TRUE.equals(in.approve()) ? "APPROVED" : "REJECTED";
        r.adminNote = note;
        r.decidedAt = Instant.now();
        return view(r, orders.findById(r.orderId).orElse(null), true);
    }

    public record Complete(String itemCondition, Integer refundAmount, Integer returnCourier, String adminNote) {}

    /** The toys are back: record their condition and the refund. Resellable toys go back into stock. */
    @PutMapping("/api/admin/returns/{id}/complete")
    @Transactional
    public Map<String, Object> complete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody Complete in) {
        AppUser me = auth.admin(h);
        ReturnRequest r = returns.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Return not found"));
        if (!"APPROVED".equals(r.status)) bad("Approve the return before completing it");
        Order o = orders.findById(r.orderId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        String cond = in.itemCondition() == null ? "" : in.itemCondition();
        if (!cond.equals("RESELLABLE") && !cond.equals("DAMAGED")) bad("Choose whether the toys can be sold again or are damaged");
        if (in.refundAmount() == null || in.refundAmount() < 0 || in.refundAmount() > o.total) bad("The refund must be between 0 and the order total (₹" + o.total + ")");
        if (in.returnCourier() == null || in.returnCourier() < 0 || in.returnCourier() > 100000) bad("Enter the return courier cost in rupees (0 if none)");
        long recovered = 0;
        if (cond.equals("RESELLABLE")) {
            for (ReturnRequest.Item i : r.items) {
                Toy t = toys.findById(i.toyId).orElse(null);
                if (t == null) continue;
                recovered += (long) Math.max(0, t.costPrice) * i.qty;
                stockSvc.change(t, i.qty, "RETURN_RESTOCK", o.id, me.email);
            }
        }
        r.itemCondition = cond;
        r.refundAmount = in.refundAmount();
        r.returnCourier = in.returnCourier();
        r.costRecovered = (int) recovered;
        if (in.adminNote() != null && !in.adminNote().isBlank()) r.adminNote = in.adminNote().trim().substring(0, Math.min(300, in.adminNote().trim().length()));
        r.status = "COMPLETED";
        r.completedAt = Instant.now();
        returns.save(r);
        int ordered = 0, back = 0;
        for (Order.Line l : o.items) ordered += l.qty;
        for (ReturnRequest x : returns.findByOrderId(o.id)) if ("COMPLETED".equals(x.status)) for (ReturnRequest.Item i : x.items) back += i.qty;
        if (back >= ordered) o.status = "RETURNED";
        return view(r, o, true);
    }

    /** The customer phoned or wrote to us, or the 7 days have passed: the admin can start a return that is already approved. */
    @PostMapping("/api/admin/orders/{id}/return")
    @Transactional
    public Map<String, Object> adminCreate(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id, @RequestBody NewReturn in) {
        auth.admin(h);
        Order o = orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"DELIVERED".equals(o.status)) bad("Only delivered orders can be returned");
        if (hasOpen(o.id)) bad("This order already has a return in progress");
        ReturnRequest r = build(o, in);
        r.status = "APPROVED";
        r.decidedAt = Instant.now();
        returns.save(r);
        return view(r, o, true);
    }
}
