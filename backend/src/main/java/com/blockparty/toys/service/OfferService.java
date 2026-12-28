package com.blockparty.toys.service;

import com.blockparty.toys.model.Offer;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.OfferRepository;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Works out the price a toy sells for right now: its normal price, or the lowest price from an offer that is live. */
@Service
public class OfferService {

    public record Best(Offer offer, int price) {}

    private final OfferRepository repo;

    public OfferService(OfferRepository repo) { this.repo = repo; }

    /** Offers that are switched on and running at this moment. */
    public List<Offer> live() {
        Instant now = Instant.now();
        return repo.findAll().stream()
            .filter(o -> o.active && o.startsAt != null && o.endsAt != null && !o.startsAt.isAfter(now) && o.endsAt.isAfter(now))
            .toList();
    }

    /** Price of one toy after this offer: percent off or rupees off, never below Rs 1 and never above the normal price. */
    public static int salePrice(Offer o, int price) {
        int off = "PERCENT".equals(o.discountType) ? price * o.discountValue / 100 : o.discountValue;
        return Math.min(price, Math.max(1, price - off));
    }

    /** The best (lowest) live offer price for this toy, or null when no live offer includes it. */
    public Best best(Toy t, List<Offer> live) {
        Best b = null;
        for (Offer o : live) {
            Set<Long> ids = CouponService.ids(o.toyIds);
            if (!ids.contains(t.id)) continue;
            int p = salePrice(o, t.price);
            if (p < t.price && (b == null || p < b.price())) b = new Best(o, p);
        }
        return b;
    }

    /** What a customer pays for one of this toy right now. */
    public int priceFor(Toy t, List<Offer> live) {
        Best b = best(t, live);
        return b == null ? t.price : b.price();
    }
}
