package com.blockparty.toys.controller;

import com.blockparty.toys.model.Offer;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReviewRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.service.OfferService;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/toys")
public class ToyController {

    private final ToyRepository repo;
    private final OfferService offers;
    private final ObjectMapper mapper;
    private final ReviewRepository reviews;

    private final OrderRepository orders;

    public ToyController(OrderRepository orders, ToyRepository repo, OfferService offers, ObjectMapper mapper, ReviewRepository reviews) {
        this.orders = orders;
        this.reviews = reviews;
        this.repo = repo;
        this.offers = offers;
        this.mapper = mapper;
    }

    /**
     * What the shop window shows for one toy. While an offer is live, "price" is the offer price (what the customer pays),
     * "regularPrice" is the normal price and "mrp" is never lower than it, so the old price is crossed out.
     * (The toy in the database is never changed: this is a copy for the browser.)
     */
    private Map<String, Object> view(Toy t, List<Offer> live, Map<Long, double[]> stats) {
        Map<String, Object> m = mapper.convertValue(t, new TypeReference<LinkedHashMap<String, Object>>() {});
        OfferService.Best b = offers.best(t, live);
        if (b != null) {
            m.put("regularPrice", t.price);
            m.put("price", b.price());
            m.put("mrp", Math.max(t.mrp, t.price));
            m.put("offerId", b.offer().id);
            m.put("offerTitle", b.offer().title);
            m.put("offerEndsAt", b.offer().endsAt.toString());
        }
        double[] st = stats.get(t.id);
        if (st != null) { // star rating from approved customer reviews
            m.put("ratingAvg", Math.round(st[0] * 10) / 10.0);
            m.put("ratingCount", (long) st[1]);
        }
        return m;
    }

    /** toy id -> {average stars, number of approved reviews} */
    private Map<Long, double[]> ratingStats() {
        Map<Long, double[]> out = new java.util.HashMap<>();
        for (Object[] row : reviews.stats()) out.put(((Number) row[0]).longValue(), new double[]{((Number) row[1]).doubleValue(), ((Number) row[2]).doubleValue()});
        return out;
    }

    // GET /api/toys?minAge=3&maxAge=5  (both optional). Only toys marked visible are returned.
    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(defaultValue = "0") int minAge,
                                          @RequestParam(defaultValue = "99") int maxAge) {
        List<Offer> live = offers.live();
        Map<Long, double[]> stats = ratingStats();
        return repo.findByActiveTrueOrderByIdAsc().stream()
            .filter(t -> t.min <= maxAge && t.max >= minAge).map(t -> view(t, live, stats)).toList();
    }

    /** Ids of the toys sold most (by pieces), best first. Unpaid online and cancelled orders do not count. */
    @GetMapping("/bestsellers")
    public List<Long> bestSellers() {
        Map<Long, Integer> sold = new java.util.HashMap<>();
        for (var o : orders.findAll()) {
            if (!List.of("PLACED", "PAID", "SHIPPED", "DELIVERED").contains(o.status)) continue;
            for (var line : o.items) if (line.toyId != null) sold.merge(line.toyId, line.qty, Integer::sum);
        }
        return sold.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed())
            .limit(16).map(Map.Entry::getKey).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> one(@PathVariable Long id) {
        List<Offer> live = offers.live();
        Map<Long, double[]> stats = ratingStats();
        return repo.findById(id).filter(t -> t.active).map(t -> ResponseEntity.ok(view(t, live, stats)))
            .orElse(ResponseEntity.notFound().build());
    }
}
