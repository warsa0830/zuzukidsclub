package com.blockparty.toys.service;

import com.blockparty.toys.client.Shiprocket;
import com.blockparty.toys.controller.SettingsController;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The delivery date and the delivery charge for a pincode.
 *  - date: asked from the courier (Shiprocket) for the real route and parcel weight, plus our packing days.
 *  - charge: the admin's pincode rules (FIXED) or the courier's own price with the shop's discount (COURIER).
 * If the courier cannot be reached the admin's pincode rules and delivery days are used, so the shop never breaks.
 * Courier answers are kept for a few hours per pincode and weight, so the courier is not asked for every page view.
 */
@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final long KEEP_MS = 3L * 3600 * 1000;   // a good answer stays 3 hours
    private static final long RETRY_MS = 5L * 60 * 1000;    // after a failure we wait 5 minutes before asking again

    /** etaDate is yyyy-MM-dd; live = the date came from the courier. */
    /** codAvailable / codFee are only worked out when cash on delivery was asked for (codFee is what the customer pays, after the shop's discount). */
    public record Result(boolean serviceable, int fee, int etaDays, String etaDate, boolean live, boolean codAvailable, int codFee) {}

    private record Cached(List<Shiprocket.Courier> list, long at) {} // list == null: the courier could not be asked

    private final SettingsController settings;
    private final ShippingService shipping;
    private final ConcurrentHashMap<String, Cached> cache = new ConcurrentHashMap<>();

    public DeliveryService(SettingsController settings, ShippingService shipping) {
        this.settings = settings;
        this.shipping = shipping;
    }

    public List<Shiprocket.Courier> couriers(String pin, double kg) { return couriers(pin, kg, false, 0); }

    /** Couriers for the route, or null when the courier is not set up or did not answer. An empty list means nobody serves the pincode
     *  (with cod = true: nobody offers cash on delivery there). */
    public List<Shiprocket.Courier> couriers(String pin, double kg, boolean cod, int value) {
        if (!shipping.configured() || pin == null || !pin.matches("\\d{6}")) return null;
        double bucket = Math.ceil(kg * 2) / 2.0; // 0.5 kg steps keep the cache useful
        int declared = cod ? Math.max(0, (int) (Math.ceil(value / 500.0) * 500)) : 0; // COD charges depend on the order value: Rs 500 steps
        String key = pin + "|" + bucket + "|" + (cod ? "cod" + declared : "pre");
        long now = System.currentTimeMillis();
        Cached c = cache.get(key);
        if (c != null && now - c.at() < (c.list() == null ? RETRY_MS : KEEP_MS)) return c.list();
        List<Shiprocket.Courier> l;
        try {
            l = new ArrayList<>(shipping.courierRates(pin, bucket, cod, declared));
        } catch (Exception e) {
            log.warn("Courier price/date lookup failed for {}: {}", pin, e.getMessage());
            l = null;
        }
        if (cache.size() > 5000) cache.clear();
        cache.put(key, new Cached(l, now));
        return l;
    }

    public Shiprocket.Courier choose(List<Shiprocket.Courier> l, String strategy) {
        if (l == null || l.isEmpty()) return null;
        if ("fastest".equals(strategy))
            return l.stream().min(Comparator.comparingInt((Shiprocket.Courier c) -> c.days() <= 0 ? 99 : c.days()).thenComparingDouble(Shiprocket.Courier::rate)).get();
        return l.stream().min(Comparator.comparingDouble(Shiprocket.Courier::rate)).get();
    }

    /** The courier price the customer pays: the courier's freight less the share the shop covers. */
    public int customerFee(Shiprocket.Courier c) {
        int freight = (int) Math.ceil(c.freight());
        int pct = settings.shipDiscountOn() ? settings.shipDiscountPercent() : 0; // discount only while the flag is on
        return Math.max(0, freight - freight * pct / 100);
    }

    /** The cash-on-delivery charge the customer pays: the courier's own COD charge less the share the shop covers. */
    public int customerCodFee(Shiprocket.Courier c) {
        int raw = (int) Math.ceil(c.codCharge());
        int pct = settings.codDiscountOn() ? settings.codDiscountPercent() : 0; // discount only while the flag is on
        return Math.max(0, raw - raw * pct / 100);
    }

    private static String dateIn(int days) { return LocalDate.now(IST).plusDays(days).toString(); }

    /**
     * Which pincodes we deliver to, the delivery date and the delivery charge all come from the courier:
     *  - the courier delivers there  -> its days (plus our packing days) and its price (less the shop's discount, if that flag is on)
     *  - the courier delivers nowhere near it -> we do not deliver to that pincode
     *  - the courier cannot be asked (not set up yet, or down) -> the fallback charge and days from Settings, so the shop keeps working
     */
    public Result quote(String pin, double kg) { return quote(pin, kg, false, 0); }

    /** @param cod true when the customer chose (or may choose) cash on delivery; @param value the items total, which the courier's COD charge depends on */
    public Result quote(String pin, double kg, boolean cod, int value) {
        int fbFee = settings.defaultDeliveryFee(), fbDays = settings.defaultEtaDays();
        List<Shiprocket.Courier> list = couriers(pin, kg);
        int fee = fbFee, days = fbDays;
        boolean serviceable = true, live = false;
        if (list != null && list.isEmpty()) {
            serviceable = false;
        } else if (list != null) {
            Shiprocket.Courier pick = choose(list, settings.courierStrategy());
            fee = customerFee(pick);
            if (pick.days() > 0) { days = settings.handlingDays() + pick.days(); live = true; }
        }
        boolean codAvail = serviceable;
        int codFee = 0;
        if (cod && serviceable) {
            codFee = settings.codEnabled() ? settings.codChargeAmount() : 0; // the fixed amount, also the backup when the courier cannot be asked
            List<Shiprocket.Courier> cl = couriers(pin, kg, true, value);
            if (cl != null && cl.isEmpty()) {
                codAvail = false; // the courier delivers here but does not offer cash on delivery
                codFee = 0;
            } else if (cl != null && settings.codEnabled() && settings.codFromCourier()) {
                codFee = customerCodFee(choose(cl, settings.courierStrategy()));
            }
        }
        return new Result(serviceable, fee, days, dateIn(days), live, codAvail, codFee);
    }
}
