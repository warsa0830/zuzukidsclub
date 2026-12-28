package com.blockparty.toys.service;

import com.blockparty.toys.client.Shiprocket;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.OrderCostRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ToyRepository;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Shipping for orders: asks the courier API for prices, books the parcel, schedules the pickup, gets the label
 * and keeps the order's tracking status up to date. Talks to Shiprocket through {@link Shiprocket}; to add another
 * provider later, put an interface in front of that class.
 *
 * Every step is saved as soon as it succeeds (no big transaction), so if a later step fails the admin can press
 * "Ship" again and it continues instead of creating a second shipment.
 */
@Service
public class ShippingService {

    private static final Logger log = LoggerFactory.getLogger(ShippingService.class);

    private final Shiprocket sr;
    private final OrderRepository orders;
    private final ToyRepository toys;
    private final OrderCostRepository costs;
    private final String pickupPin;
    private final String pickupLocation;
    private final int itemGrams;
    private final int packGrams;
    private final int[] box;
    private final NotifyService notifier;
    private final Set<String> busy = ConcurrentHashMap.newKeySet();

    public ShippingService(Shiprocket sr, OrderRepository orders, ToyRepository toys, OrderCostRepository costs,
                           @Value("${shipping.pickup-pincode:}") String pickupPin,
                           @Value("${shiprocket.pickup-location:Primary}") String pickupLocation,
                           @Value("${shipping.default-item-grams:400}") int itemGrams,
                           @Value("${shipping.packaging-grams:150}") int packGrams,
                           @Value("${shipping.box-cm:25x20x12}") String boxCm,
                           NotifyService notifier) {
        this.notifier = notifier;
        this.sr = sr;
        this.orders = orders;
        this.toys = toys;
        this.costs = costs;
        this.pickupPin = pickupPin == null ? "" : pickupPin.trim();
        this.pickupLocation = pickupLocation;
        this.itemGrams = itemGrams;
        this.packGrams = packGrams;
        int[] b = {25, 20, 12};
        try {
            String[] p = boxCm.toLowerCase().split("x");
            if (p.length == 3) b = new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim())};
        } catch (Exception ignored) { /* keep the default box */ }
        this.box = b;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    public boolean configured() { return sr.configured() && pickupPin.matches("\\d{6}"); }

    private Order find(String id) {
        return orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    private Order save(String id, Consumer<Order> change) {
        Order o = find(id);
        change.accept(o);
        return orders.save(o);
    }

    /** Orders that may be sent: paid online, or cash on delivery. */
    public boolean eligible(Order o) {
        return "PAID".equals(o.status) || ("PLACED".equals(o.status) && "COD".equals(o.paymentMethod))
            || ("SHIPPED".equals(o.status) && o.trackingNo == null);
    }

    private boolean isCod(Order o) { return "COD".equals(o.paymentMethod); }

    /** Parcel weight in kg: each toy's own weight (or the shop default) times quantity, plus the box. */
    public double weightKg(Order o) { return weightKg(o.items); }

    /** Same, for any list of bag lines (used to price delivery before the order exists). */
    public double weightKg(Collection<Order.Line> items) {
        long grams = packGrams;
        for (Order.Line l : items) {
            int g = toys.findById(l.toyId).map(t -> t.weightGrams).orElse(0);
            grams += (long) (g > 0 ? g : itemGrams) * Math.max(1, l.qty);
        }
        return Math.max(0.1, Math.round(grams / 10.0) / 100.0); // 2 decimals
    }

    public String pickupPincode() { return pickupPin; }

    /** Couriers that can deliver a parcel of this weight to a pincode, with price and delivery days (customer side: delivery date and charge). */
    public List<Shiprocket.Courier> courierRates(String deliveryPin, double kg, boolean cod, int declaredValue) {
        needSetup();
        return sr.rates(pickupPin, deliveryPin, kg, cod, declaredValue);
    }

    private void needSetup() {
        if (!sr.configured()) bad("Shipping is not set up: add SHIPROCKET_EMAIL and SHIPROCKET_PASSWORD");
        if (!pickupPin.matches("\\d{6}")) bad("Shipping is not set up: add SHIP_PICKUP_PINCODE (the 6-digit pincode of your pickup address)");
    }

    // ---------- price ----------

    /** All couriers that can deliver this order, with prices. Cheapest first. */
    public List<Shiprocket.Courier> rates(Order o) {
        needSetup();
        List<Shiprocket.Courier> l = new ArrayList<>(sr.rates(pickupPin, o.pincode, weightKg(o), isCod(o)));
        l.sort(Comparator.comparingDouble(Shiprocket.Courier::rate));
        return l;
    }

    private Shiprocket.Courier choose(List<Shiprocket.Courier> l, String strategy) {
        if ("fastest".equals(strategy))
            return l.stream().min(Comparator.comparingInt((Shiprocket.Courier c) -> c.days() <= 0 ? 99 : c.days()).thenComparingDouble(Shiprocket.Courier::rate)).get();
        return l.stream().min(Comparator.comparingDouble(Shiprocket.Courier::rate)).get();
    }

    // ---------- book ----------

    /** Creates the shipment, books the courier, asks for the pickup and gets the label. courierId or strategy (cheapest / fastest) picks the courier. */
    public Map<String, Object> ship(String id, Integer courierId, String strategy) {
        needSetup();
        if (!busy.add(id)) bad("This order is already being shipped, please wait a moment");
        try {
            Order o = find(id);
            if (o.shipmentId != null && o.trackingNo != null) bad("A courier is already booked for this order (" + o.courierName + "). Cancel that shipment first to book another.");
            if (!eligible(o)) bad("Only paid orders or cash-on-delivery orders can be shipped");

            List<Shiprocket.Courier> list = rates(o);
            if (list.isEmpty()) bad("No courier delivers to pincode " + o.pincode + " from " + pickupPin);
            Shiprocket.Courier pick;
            if (courierId != null) pick = list.stream().filter(c -> c.id() == courierId).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "That courier is not available for this parcel any more. Get the rates again."));
            else pick = choose(list, strategy);

            // 1. the order at Shiprocket (skipped when an earlier try already got this far)
            if (o.shipmentId == null) {
                JsonNode r = sr.createOrder(orderPayload(o));
                long shipId = r.path("shipment_id").asLong(0), srId = r.path("order_id").asLong(0);
                if (shipId == 0) bad("Shiprocket did not create the shipment: " + r.path("message").asText("unknown reason"));
                o = save(id, x -> { x.srOrderId = srId; x.shipmentId = shipId; });
            }

            // 2. the courier and its tracking number (AWB)
            JsonNode a = sr.assignAwb(o.shipmentId, pick.id());
            JsonNode d = a.path("response").path("data");
            String awb = d.path("awb_code").asText("");
            if (awb.isEmpty()) bad("Shiprocket could not book " + pick.name() + ": "
                + a.path("message").asText(d.path("awb_assign_error").asText("try another courier")));
            String courier = d.path("courier_name").asText(pick.name());
            int freight = (int) Math.ceil(pick.freight()), cod = isCod(o) ? (int) Math.ceil(pick.codCharge()) : 0;
            Instant now = Instant.now();
            o = save(id, x -> {
                x.trackingNo = clip(awb, 60);
                x.courierName = clip(courier, 80);
                x.shipmentStatus = "AWB ASSIGNED";
                x.shipmentUpdatedAt = now;
                x.freightCharge = freight;
                if (pick.days() > 0) x.expectedDelivery = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(pick.days() + 1L).toString(); // booked courier's days (+1 for pickup)
                x.codCharge = cod;
                x.status = "SHIPPED";
                if (x.shippedAt == null) x.shippedAt = now;
            });

            notifier.order(id, "SHIPPED");

            // 3. pickup and label: the parcel is already booked, so a failure here is only a warning
            List<String> warnings = new ArrayList<>();
            try {
                JsonNode p = sr.pickup(o.shipmentId);
                if (p.path("pickup_status").asInt(1) == 0) warnings.add("Pickup was not scheduled: " + p.path("message").asText("try 'Schedule pickup'"));
            } catch (ResponseStatusException e) { warnings.add("Pickup was not scheduled: " + e.getReason()); }
            try {
                String url = sr.label(o.shipmentId);
                if (!url.isEmpty()) save(id, x -> x.labelUrl = clip(url, 500));
                else warnings.add("The label is not ready yet: press 'Print label' in a minute");
            } catch (ResponseStatusException e) { warnings.add("Label failed: " + e.getReason()); }

            Order fin = o;
            costs.findById(id).ifPresent(c -> { // the real courier bill replaces the estimate (unless the owner typed their own)
                if (c.actual == 0) { c.courier = fin.freightCharge; if (fin.codCharge > 0) c.paymentCharge = fin.codCharge; costs.save(c); }
            });

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("trackingNo", awb);
            out.put("courierName", courier);
            out.put("freight", freight + cod);
            out.put("status", "SHIPPED");
            out.put("warnings", warnings);
            return out;
        } finally {
            busy.remove(id);
        }
    }

    public Map<String, Object> schedulePickup(String id) {
        Order o = find(id);
        if (o.shipmentId == null) bad("No courier is booked for this order yet");
        JsonNode p = sr.pickup(o.shipmentId);
        return Map.of("ok", p.path("pickup_status").asInt(1) != 0, "message", p.path("message").asText(""));
    }

    /** A fresh label PDF link (the saved one can expire). */
    public String label(String id) {
        Order o = find(id);
        if (o.shipmentId == null) bad("No courier is booked for this order yet");
        String url = sr.label(o.shipmentId);
        if (url.isEmpty()) bad("The label is not ready yet, try again in a minute");
        save(id, x -> x.labelUrl = clip(url, 500));
        return url;
    }

    /** Cancels the booking at the courier and puts the order back to "ready to ship". */
    public void cancelShipment(String id) {
        Order o = find(id);
        if (o.srOrderId == null) bad("No courier is booked for this order");
        if ("DELIVERED".equals(o.status)) bad("This order is already delivered");
        sr.cancel(o.srOrderId);
        save(id, x -> {
            x.srOrderId = null; x.shipmentId = null; x.trackingNo = null; x.courierName = null; x.labelUrl = null;
            x.trackUrl = null; x.shipmentStatus = null; x.freightCharge = 0; x.codCharge = 0;
            x.shipAttempts++;
            if (x.notified != null) x.notified = Arrays.stream(x.notified.split(",")).filter(e -> !e.equals("SHIPPED") && !e.equals("OUT_FOR_DELIVERY")).collect(java.util.stream.Collectors.joining(","));
            if ("SHIPPED".equals(x.status)) { x.status = isCod(x) ? "PLACED" : "PAID"; x.shippedAt = null; }
        });
    }

    // ---------- tracking ----------

    /** Asks the courier API where the parcel is now and updates the order. */
    public Map<String, Object> refresh(String id) {
        Order o = find(id);
        if (o.trackingNo == null || o.shipmentId == null) bad("No courier is booked for this order");
        JsonNode t = sr.track(o.trackingNo).path("tracking_data");
        String status = "";
        JsonNode tr = t.path("shipment_track");
        if (tr.isArray() && tr.size() > 0) status = tr.get(0).path("current_status").asText("");
        Order n = applyTracking(id, status, t.path("track_url").asText(""));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("shipmentStatus", n.shipmentStatus);
        out.put("status", n.status);
        out.put("trackUrl", n.trackUrl);
        return out;
    }

    /** Saves a status coming from the API or the webhook. "Delivered" also moves the order to DELIVERED, which starts the return window. */
    public Order applyTracking(String id, String status, String trackUrl) {
        Order saved = save(id, x -> {
            Instant now = Instant.now();
            if (status != null && !status.isBlank()) x.shipmentStatus = clip(status.trim(), 60);
            if (trackUrl != null && !trackUrl.isBlank()) x.trackUrl = clip(trackUrl.trim(), 300);
            x.shipmentUpdatedAt = now;
            String u = status == null ? "" : status.toUpperCase();
            boolean delivered = u.contains("DELIVERED") && !u.contains("RTO") && !u.contains("UNDELIVERED");
            if (delivered && !List.of("DELIVERED", "CANCELLED", "RETURNED").contains(x.status)) {
                x.status = "DELIVERED";
                if (x.shippedAt == null) x.shippedAt = now;
                if (x.deliveredAt == null) x.deliveredAt = now;
            }
            // RTO (parcel coming back) is only shown on the order; the owner decides what to do with it.
        });
        String up = status == null ? "" : status.toUpperCase();
        if (up.contains("OUT FOR DELIVERY") && !up.contains("RTO")) notifier.order(id, "OUT_FOR_DELIVERY");
        else if (up.contains("DELIVERED") && !up.contains("RTO") && !up.contains("UNDELIVERED")) notifier.order(id, "DELIVERED");
        return saved;
    }

    public Optional<Order> byAwb(String awb) { return orders.findFirstByTrackingNo(awb); }

    /** Safety net in case a webhook is missed: every 30 minutes check parcels that are on their way. */
    @Scheduled(initialDelay = 120_000, fixedDelay = 1_800_000)
    public void poll() {
        if (!sr.configured()) return;
        for (Order o : orders.findTop100ByStatusAndShipmentIdIsNotNullAndTrackingNoIsNotNull("SHIPPED")) {
            try { refresh(o.id); } catch (Exception e) { log.warn("Tracking check failed for order {}: {}", o.id, e.getMessage()); }
        }
    }

    // ---------- the order we send to the courier API ----------

    private Map<String, Object> orderPayload(Order o) {
        String pin = o.pincode == null ? "" : o.pincode.trim();
        boolean haveState = o.state != null && !o.state.isBlank(); // new orders carry the state the customer chose
        String[] loc = haveState ? null : sr.locality(pin);
        String state = haveState ? o.state.trim() : loc != null ? loc[1] : stateFromPin(pin);
        if (state == null) bad("Could not work out the state for pincode " + pin + ". Please check the pincode.");
        String city = o.city != null && !o.city.isBlank() ? o.city.trim() : (loc != null ? loc[0] : "");
        String full = o.name == null ? "Customer" : o.name.trim();
        int sp = full.indexOf(' ');
        String first = sp > 0 ? full.substring(0, sp) : full, last = sp > 0 ? full.substring(sp + 1) : "";
        String digits = o.phone == null ? "" : o.phone.replaceAll("\\D", "");
        if (digits.length() > 10) digits = digits.substring(digits.length() - 10);
        if (digits.length() != 10) bad("The customer's phone number must have 10 digits to ship");

        List<Map<String, Object>> items = new ArrayList<>();
        for (Order.Line l : o.items) {
            Map<String, Object> it = new LinkedHashMap<>();
            String sku = toys.findById(l.toyId).map(t -> t.sku).filter(s -> s != null && !s.isBlank()).orElse("T" + l.toyId);
            it.put("name", l.name == null ? "Toy" : l.name);
            it.put("sku", sku);
            it.put("units", Math.max(1, l.qty));
            it.put("selling_price", l.price);
            items.add(it);
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("order_id", o.shipAttempts == 0 ? o.id : o.id + "-R" + o.shipAttempts); // must be new each time a shipment is cancelled and made again
        m.put("order_date", LocalDateTime.ofInstant(o.createdAt == null ? Instant.now() : o.createdAt, ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        m.put("pickup_location", pickupLocation);
        m.put("billing_customer_name", first);
        m.put("billing_last_name", last);
        m.put("billing_address", o.address);
        m.put("billing_city", city);
        m.put("billing_pincode", pin);
        m.put("billing_state", state);
        m.put("billing_country", "India");
        m.put("billing_email", o.email);
        m.put("billing_phone", digits);
        m.put("shipping_is_billing", true);
        m.put("order_items", items);
        m.put("payment_method", isCod(o) ? "COD" : "Prepaid");
        m.put("sub_total", o.total); // the amount the customer pays; for cash on delivery this is what the courier collects
        m.put("length", box[0]);
        m.put("breadth", box[1]);
        m.put("height", box[2]);
        m.put("weight", weightKg(o));
        return m;
    }

    private static String clip(String s, int n) { return s == null ? null : (s.length() > n ? s.substring(0, n) : s); }

    /** Backup when the courier API cannot tell the state. Only the big, clear-cut pincode ranges are listed; Bihar, Jharkhand and the north-east share ranges, so those return null (the order then asks for a pincode check instead of guessing). */
    static String stateFromPin(String pin) {
        if (pin == null || !pin.matches("\\d{6}")) return null;
        int p3 = Integer.parseInt(pin.substring(0, 3)), p2 = Integer.parseInt(pin.substring(0, 2));
        if (p3 == 403) return "Goa";
        if (p3 == 744) return "Andaman and Nicobar Islands";
        if (p3 == 737) return "Sikkim";
        if (p3 == 605) return "Puducherry";
        if (p2 == 11) return "Delhi";
        if (p2 == 12 || p2 == 13) return "Haryana";
        if (p2 >= 14 && p2 <= 16) return "Punjab";
        if (p2 == 17) return "Himachal Pradesh";
        if (p2 == 18 || p2 == 19) return "Jammu and Kashmir";
        if (p2 >= 20 && p2 <= 28) return "Uttar Pradesh";
        if (p2 >= 30 && p2 <= 34) return "Rajasthan";
        if (p2 >= 36 && p2 <= 39) return "Gujarat";
        if (p2 >= 40 && p2 <= 44) return "Maharashtra";
        if (p2 >= 45 && p2 <= 48) return "Madhya Pradesh";
        if (p2 == 49) return "Chhattisgarh";
        if (p2 == 50) return "Telangana";
        if (p2 >= 51 && p2 <= 53) return "Andhra Pradesh";
        if (p2 >= 56 && p2 <= 59) return "Karnataka";
        if (p2 >= 60 && p2 <= 64) return "Tamil Nadu";
        if (p2 >= 67 && p2 <= 69) return "Kerala";
        if (p2 >= 70 && p2 <= 74) return "West Bengal";
        if (p2 >= 75 && p2 <= 77) return "Odisha";
        return null;
    }
}
