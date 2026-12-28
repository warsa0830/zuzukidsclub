package com.blockparty.toys.controller;

import com.blockparty.toys.model.Offer;
import com.blockparty.toys.repository.OfferRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.CouponService;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/** Sales with an end time: shoppers see them on the Offers page, the admin creates them in the Offers tab. */
@RestController
public class OfferController {

    private final OfferRepository repo;
    private final Auth auth;

    public OfferController(OfferRepository repo, Auth auth) {
        this.repo = repo;
        this.auth = auth;
    }

    private static String label(Offer o) { return ("PERCENT".equals(o.discountType) ? o.discountValue + "%" : "₹" + o.discountValue) + " OFF"; }

    private static List<Long> idList(String csv) {
        List<Long> l = new ArrayList<>(CouponService.ids(csv));
        Collections.sort(l);
        return l;
    }

    /** Offers that are running now, plus ones starting within two weeks. Ended or switched-off offers are not listed. */
    @GetMapping("/api/offers")
    public List<Map<String, Object>> publicList() {
        Instant now = Instant.now();
        List<Offer> list = new ArrayList<>();
        for (Offer o : repo.findAll())
            if (o.active && o.startsAt != null && o.endsAt != null && o.endsAt.isAfter(now) && o.startsAt.isBefore(now.plus(Duration.ofDays(14)))) list.add(o);
        list.sort(Comparator.comparing((Offer o) -> o.endsAt));
        List<Map<String, Object>> out = new ArrayList<>();
        for (Offer o : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.id);
            m.put("title", o.title);
            m.put("label", label(o));
            m.put("startsAt", o.startsAt.toString());
            m.put("endsAt", o.endsAt.toString());
            m.put("live", !o.startsAt.isAfter(now));
            m.put("toyIds", idList(o.toyIds));
            out.add(m);
        }
        return out;
    }

    // ---------- admin ----------

    @GetMapping("/api/admin/offers")
    public List<Map<String, Object>> all(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        Instant now = Instant.now();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Offer o : repo.findAllByOrderByIdDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.id);
            m.put("title", o.title);
            m.put("discountType", o.discountType);
            m.put("discountValue", o.discountValue);
            m.put("toyIds", o.toyIds == null ? "" : o.toyIds);
            m.put("startsAt", o.startsAt == null ? "" : o.startsAt.toString());
            m.put("endsAt", o.endsAt == null ? "" : o.endsAt.toString());
            m.put("active", o.active);
            m.put("status", !o.active ? "OFF" : o.endsAt == null || o.endsAt.isBefore(now) ? "ENDED" : o.startsAt != null && o.startsAt.isAfter(now) ? "SCHEDULED" : "LIVE");
            m.put("label", label(o));
            out.add(m);
        }
        return out;
    }

    @PostMapping("/api/admin/offers")
    @Transactional
    public Offer create(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Map<String, Object> in) {
        auth.admin(h);
        Offer o = new Offer();
        fill(o, in, true);
        return repo.save(o);
    }

    @PutMapping("/api/admin/offers/{id}")
    @Transactional
    public Offer update(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody Map<String, Object> in) {
        auth.admin(h);
        Offer o = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
        fill(o, in, false);
        return repo.save(o);
    }

    @DeleteMapping("/api/admin/offers/{id}")
    @Transactional
    public Map<String, Boolean> delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        repo.deleteById(id);
        return Map.of("deleted", true);
    }

    private void fill(Offer o, Map<String, Object> in, boolean isNew) {
        String title = str(in.get("title"));
        if (title.length() < 3 || title.length() > 80) bad("Give the offer a name of 3 to 80 characters");
        o.title = title;
        o.discountType = "FLAT".equals(str(in.get("discountType"))) ? "FLAT" : "PERCENT";
        o.discountValue = num(in.get("discountValue"));
        if (o.discountValue < 1) bad("Enter the discount");
        if ("PERCENT".equals(o.discountType) && o.discountValue > 90) bad("Percentage can be at most 90");
        String ids = str(in.get("toyIds")).replaceAll("[^0-9,]", "");
        if (CouponService.ids(ids).isEmpty()) bad("Choose at least one toy for this offer");
        o.toyIds = ids.length() > 4000 ? ids.substring(0, ids.lastIndexOf(',', 4000)) : ids;
        Instant now = Instant.now();
        o.startsAt = parse(str(in.get("startsAt")), now);
        Instant ends = parse(str(in.get("endsAt")), null);
        if (ends == null) bad("Choose when the offer ends");
        if (!ends.isAfter(o.startsAt)) bad("The end time must be after the start time");
        if (isNew && !ends.isAfter(now)) bad("The end time must be in the future");
        o.endsAt = ends;
        o.active = !in.containsKey("active") || bool(in.get("active"));
    }

    private static Instant parse(String s, Instant fallback) {
        if (s.isBlank()) return fallback;
        try { return Instant.parse(s); } catch (Exception e) { bad("Choose a valid date and time"); return null; }
    }
    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
    private static int num(Object o) { try { return o == null || String.valueOf(o).isBlank() ? 0 : (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0; } }
    private static boolean bool(Object o) { return o instanceof Boolean b ? b : "true".equalsIgnoreCase(str(o)); }
    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
