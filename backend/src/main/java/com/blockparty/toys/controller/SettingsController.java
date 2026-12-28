package com.blockparty.toys.controller;

import com.blockparty.toys.model.Setting;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Store settings: bag discount and delivery charges by pincode. Anyone can read them, only admins can change them. */
@RestController
public class SettingsController {

    public static final String DISCOUNT_PERCENT = "discountPercent";       // 0 turns the extra discount off
    public static final String DISCOUNT_ABOVE = "discountAbove";           // rupees
    public static final String FREE_DELIVERY_ABOVE = "freeDeliveryAbove";  // rupees
    public static final String DEFAULT_DELIVERY_FEE = "defaultDeliveryFee"; // rupees: only used when the courier cannot be asked
    public static final String DEFAULT_ETA_DAYS = "defaultEtaDays";         // days: only used when the courier cannot be asked
    public static final String COURIER_STRATEGY = "courierStrategy";        // which courier the date and price follow: cheapest or fastest
    public static final String HANDLING_DAYS = "handlingDays";              // days we need to pack and hand the parcel over, added to the courier's days
    public static final String SHIP_DISCOUNT_ON = "shipDiscountEnabled";    // true: the shop pays part of the courier price for the customer
    public static final String SHIP_DISCOUNT = "shipDiscountPercent";       // percent of the courier price the shop pays (only while the flag above is on)
    public static final String REPLACEMENT_DAYS = "replacementDays";        // customers can ask for a replacement/return within this many days of delivery
    public static final String COD_ENABLED = "codChargeEnabled";           // true: add a handling charge to cash-on-delivery orders
    public static final String COD_SOURCE = "codChargeSource";             // COURIER = the courier's own cash-on-delivery charge for that pincode; FIXED = the amount below
    public static final String COD_DISCOUNT_ON = "codDiscountEnabled";     // true: the shop pays part of the COD charge for the customer
    public static final String COD_DISCOUNT = "codDiscountPercent";         // percent of the COD charge the shop pays (only while the flag above is on)
    public static final String COD_CHARGE = "codCharge";                    // rupees

    private final SettingRepository repo;
    private final Auth auth;

    public SettingsController(SettingRepository repo, Auth auth) {
        this.repo = repo;
        this.auth = auth;
    }

    public record Update(Integer discountPercent, Integer discountAbove, Integer freeDeliveryAbove, Integer defaultDeliveryFee,
                         Integer defaultEtaDays, Boolean codChargeEnabled, Integer codCharge, String codChargeSource, Boolean codDiscountEnabled, Integer codDiscountPercent,
                         Integer replacementDays, String courierStrategy, Integer handlingDays, Boolean shipDiscountEnabled, Integer shipDiscountPercent) {}

    private int get(String key, int fallback) {
        return repo.findById(key).map(s -> {
            try { return Integer.parseInt(s.val); } catch (NumberFormatException e) { return fallback; }
        }).orElse(fallback);
    }

    public boolean codEnabled() { return repo.findById(COD_ENABLED).map(x -> "true".equals(x.val)).orElse(false); }
    public int codChargeAmount() { return get(COD_CHARGE, 50); }
    public boolean codFromCourier() { return repo.findById(COD_SOURCE).map(x -> !"FIXED".equals(x.val)).orElse(true); }
    public boolean codDiscountOn() { return repo.findById(COD_DISCOUNT_ON).map(x -> "true".equals(x.val)).orElse(false); }
    public int codDiscountPercent() { return get(COD_DISCOUNT, 0); }

    public String courierStrategy() { return repo.findById(COURIER_STRATEGY).map(x -> "fastest".equals(x.val) ? "fastest" : "cheapest").orElse("cheapest"); }
    public int handlingDays() { return get(HANDLING_DAYS, 1); }
    public boolean shipDiscountOn() { return repo.findById(SHIP_DISCOUNT_ON).map(x -> "true".equals(x.val)).orElse(false); }
    public int shipDiscountPercent() { return get(SHIP_DISCOUNT, 0); }

    public int replacementDays() { return get(REPLACEMENT_DAYS, 7); }

    public int discountPercent() { return get(DISCOUNT_PERCENT, 5); }
    public int discountAbove() { return get(DISCOUNT_ABOVE, 1499); }
    public int freeDeliveryAbove() { return get(FREE_DELIVERY_ABOVE, 999); }
    public int defaultDeliveryFee() { return get(DEFAULT_DELIVERY_FEE, 59); }
    public int defaultEtaDays() { return get(DEFAULT_ETA_DAYS, 5); }

    public int discountFor(int itemsTotal) {
        int pct = discountPercent();
        return pct > 0 && itemsTotal >= discountAbove() ? itemsTotal * pct / 100 : 0;
    }

    private Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(DISCOUNT_PERCENT, discountPercent());
        m.put(DISCOUNT_ABOVE, discountAbove());
        m.put(FREE_DELIVERY_ABOVE, freeDeliveryAbove());
        m.put(DEFAULT_DELIVERY_FEE, defaultDeliveryFee());
        m.put(DEFAULT_ETA_DAYS, defaultEtaDays());
        m.put(COURIER_STRATEGY, courierStrategy());
        m.put(HANDLING_DAYS, handlingDays());
        m.put(SHIP_DISCOUNT_ON, shipDiscountOn());
        m.put(SHIP_DISCOUNT, shipDiscountPercent());
        m.put(REPLACEMENT_DAYS, replacementDays());
        m.put(COD_ENABLED, codEnabled());
        m.put(COD_CHARGE, codChargeAmount());
        m.put(COD_SOURCE, codFromCourier() ? "COURIER" : "FIXED");
        m.put(COD_DISCOUNT_ON, codDiscountOn());
        m.put(COD_DISCOUNT, codDiscountPercent());
        return m;
    }

    private static void bad(String msg) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, msg); }

    @GetMapping("/api/settings")
    public Map<String, Object> publicSettings() {
        return view();
    }

    @GetMapping("/api/admin/settings")
    public Map<String, Object> adminSettings(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return view();
    }

    @PutMapping("/api/admin/settings")
    public Map<String, Object> save(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Update u) {
        auth.admin(h);
        if (u.discountPercent() == null || u.discountPercent() < 0 || u.discountPercent() > 90) bad("Discount must be between 0 and 90 percent");
        if (u.discountAbove() == null || u.discountAbove() < 1 || u.discountAbove() > 1_000_000) bad("Enter a valid minimum bag amount");
        if (u.freeDeliveryAbove() == null || u.freeDeliveryAbove() < 0 || u.freeDeliveryAbove() > 1_000_000) bad("Enter a valid free-delivery amount");
        if (u.defaultDeliveryFee() == null || u.defaultDeliveryFee() < 0 || u.defaultDeliveryFee() > 5000) bad("Delivery fee must be between 0 and 5000");
        repo.save(new Setting(DISCOUNT_PERCENT, String.valueOf(u.discountPercent())));
        repo.save(new Setting(DISCOUNT_ABOVE, String.valueOf(u.discountAbove())));
        repo.save(new Setting(FREE_DELIVERY_ABOVE, String.valueOf(u.freeDeliveryAbove())));
        if (u.defaultEtaDays() == null || u.defaultEtaDays() < 0 || u.defaultEtaDays() > 60) bad("Delivery days must be between 0 and 60");
        repo.save(new Setting(DEFAULT_DELIVERY_FEE, String.valueOf(u.defaultDeliveryFee())));
        repo.save(new Setting(DEFAULT_ETA_DAYS, String.valueOf(u.defaultEtaDays())));
        if (u.courierStrategy() != null) repo.save(new Setting(COURIER_STRATEGY, "fastest".equals(u.courierStrategy()) ? "fastest" : "cheapest"));
        if (u.handlingDays() != null) {
            if (u.handlingDays() < 0 || u.handlingDays() > 30) bad("Packing days must be between 0 and 30");
            repo.save(new Setting(HANDLING_DAYS, String.valueOf(u.handlingDays())));
        }
        if (u.shipDiscountEnabled() != null) repo.save(new Setting(SHIP_DISCOUNT_ON, String.valueOf(u.shipDiscountEnabled())));
        if (u.shipDiscountPercent() != null) {
            if (u.shipDiscountPercent() < 0 || u.shipDiscountPercent() > 100) bad("Delivery discount must be between 0 and 100 percent");
            repo.save(new Setting(SHIP_DISCOUNT, String.valueOf(u.shipDiscountPercent())));
        }
        if (u.replacementDays() != null) {
            if (u.replacementDays() < 0 || u.replacementDays() > 60) bad("Replacement days must be between 0 and 60");
            repo.save(new Setting(REPLACEMENT_DAYS, String.valueOf(u.replacementDays())));
        }
        if (u.codCharge() != null) {
            if (u.codCharge() < 0 || u.codCharge() > 5000) bad("Cash on delivery charge must be between 0 and 5000");
            repo.save(new Setting(COD_CHARGE, String.valueOf(u.codCharge())));
        }
        if (u.codChargeSource() != null) repo.save(new Setting(COD_SOURCE, "FIXED".equals(u.codChargeSource()) ? "FIXED" : "COURIER"));
        if (u.codDiscountEnabled() != null) repo.save(new Setting(COD_DISCOUNT_ON, String.valueOf(u.codDiscountEnabled())));
        if (u.codDiscountPercent() != null) {
            if (u.codDiscountPercent() < 0 || u.codDiscountPercent() > 100) bad("COD discount must be between 0 and 100 percent");
            repo.save(new Setting(COD_DISCOUNT, String.valueOf(u.codDiscountPercent())));
        }
        if (u.codChargeEnabled() != null) repo.save(new Setting(COD_ENABLED, String.valueOf(u.codChargeEnabled())));
        return view();
    }
}
