package com.blockparty.toys.controller;

import com.blockparty.toys.dto.OrderRequest;
import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.model.ToyColor;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.CouponService;
import com.blockparty.toys.model.Offer;
import com.blockparty.toys.service.DeliveryService;
import com.blockparty.toys.service.OfferService;
import com.blockparty.toys.service.ShippingService;
import com.blockparty.toys.service.MailService;
import com.blockparty.toys.service.NotifyService;
import com.blockparty.toys.service.PaymentService;
import com.blockparty.toys.service.PincodeService;
import com.blockparty.toys.service.StockService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    /** This is a retail shop, not a bulk seller: at most this many of the same toy in one order. */
    public static final int MAX_PER_TOY = 3;


    private final ToyRepository toys;
    private final OrderRepository orders;
    private final PaymentService payments;
    private final Auth auth;
    private final StockService stockSvc;
    private final SettingsController settings;
    private final MailService mailer;
    private final PincodeService pincodes;
    private final NotifyService notifier;
    private final CouponService couponSvc;
    private final DeliveryService deliverySvc;
    private final OfferService offerSvc;
    private final ShippingService shippingSvc;

    @Value("${shop.name:ZuzuKidsClub}") private String shopName;

    public OrderController(ToyRepository toys, OrderRepository orders, PaymentService payments, StockService stockSvc, Auth auth, SettingsController settings,
                           MailService mailer, PincodeService pincodes, NotifyService notifier, CouponService couponSvc, DeliveryService deliverySvc, ShippingService shippingSvc, OfferService offerSvc) {
        this.offerSvc = offerSvc;
        this.deliverySvc = deliverySvc;
        this.shippingSvc = shippingSvc;
        this.couponSvc = couponSvc;
        this.notifier = notifier;
        this.pincodes = pincodes;
        this.settings = settings;
        this.mailer = mailer;
        this.toys = toys;
        this.orders = orders;
        this.payments = payments;
        this.auth = auth;
        this.stockSvc = stockSvc;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestHeader(value = "Authorization", required = false) String ah,
                                      @RequestBody OrderRequest r) {
        AppUser user = auth.user(ah); // login is required to place an order
        require(r.name(), ".{2,80}", "Enter your name");
        require(r.email(), "[^@\\s]+@[^@\\s]+\\.[^@\\s]+", "Enter a valid email");
        require(r.phone(), "[6-9]\\d{9}", "Enter a 10-digit mobile number");
        require(r.address(), ".{5,200}", "Enter your full address");
        require(r.city(), ".{2,60}", "Enter your city");
        require(r.pincode(), "\\d{6}", "Enter a 6-digit pincode");
        require(r.state(), ".{2,60}", "Choose your state");
        if (!r.address().matches(".*[A-Za-z].*")) bad("Enter your flat or house number and your area");
        PincodeService.Info pinInfo = pincodes.lookup(r.pincode().trim()); // null = could not check, then we do not block
        if (pinInfo != null && !pinInfo.valid()) bad("We could not find pincode " + r.pincode().trim() + ". Please check it.");
        if (!"COD".equals(r.paymentMethod()) && !"ONLINE".equals(r.paymentMethod())) bad("Choose a payment method");
        if (r.items() == null || r.items().isEmpty()) bad("Your bag is empty");

        String oid = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        int total = 0; // prices always come from the database, never from the browser
        List<Order.Line> lines = new ArrayList<>();
        List<CouponService.Line> couponLines = new ArrayList<>();
        Map<Long, Integer> perToy = new HashMap<>();
        List<Offer> liveOffers = offerSvc.live(); // sales running right now
        for (var it : r.items()) {
            if (it.qty() < 1) bad("Invalid quantity");
            if (perToy.merge(it.id(), it.qty(), Integer::sum) > MAX_PER_TOY) bad("You can buy up to " + MAX_PER_TOY + " of each toy in one order");
            Toy t = toys.findById(it.id()).filter(x -> x.active)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "A toy in your bag is no longer available"));
            ToyColor col = null;
            if (!t.colors.isEmpty()) { // a toy with colour options: the customer must choose one, and that colour's own stock counts
                col = t.colorNamed(it.color());
                if (col == null) bad("Please choose a colour for " + t.name);
            }
            int have = col != null ? col.stock : t.stock;
            String label = col != null ? t.name + " (" + col.name + ")" : t.name;
            if (have < it.qty()) bad(have == 0 ? label + " is sold out" : "Only " + have + " left of " + label);
            stockSvc.change(t, col == null ? null : col.name, -it.qty(), "ONLINE_ORDER", oid, user.email); // the shared stock goes down at once
            int unit = offerSvc.priceFor(t, liveOffers); // normal price, or the offer price while an offer is live
            total += unit * it.qty();
            Order.Line l = new Order.Line();
            l.toyId = t.id;
            l.name = label; // "Toy name (Red)" so the packing list, invoice and returns all show the colour
            l.color = col == null ? null : col.name;
            l.price = unit;
            l.qty = it.qty();
            l.gstRate = t.gstRate;
            lines.add(l);
            couponLines.add(new CouponService.Line(t, it.qty(), unit));
        }
        // the date comes from the courier; the charge follows the admin Settings (pincode rules, or the courier's own price)
        boolean isCod = "COD".equals(r.paymentMethod());
        DeliveryService.Result dq = deliverySvc.quote(r.pincode().trim(), shippingSvc.weightKg(lines), isCod, total);
        if (!dq.serviceable()) bad("Sorry, no courier delivers to pincode " + r.pincode().trim() + " yet");
        if (isCod && !dq.codAvailable()) bad("Cash on delivery is not available for pincode " + r.pincode().trim() + ". Please pay online.");
        int delivery = total >= settings.freeDeliveryAbove() ? 0 : dq.fee();
        int discount = settings.discountFor(total); // percentage and minimum come from the admin Settings page
        int couponOff = 0;
        String couponCode = null;
        if (r.couponCode() != null && !r.couponCode().isBlank()) { // checked again here: the browser's number is never trusted
            CouponService.Result cr = couponSvc.evaluate(user, r.couponCode(), couponLines, total, discount);
            couponOff = cr.discount();
            couponCode = cr.coupon().code;
        }
        discount += couponOff; // "discount" on the order = bag discount + coupon, so invoices and reports stay right
        int codFee = isCod ? dq.codFee() : 0; // the courier's COD charge (or the fixed amount) after the shop's discount, see admin Settings
        int grand = total - discount + delivery + codFee;

        Order o = new Order();
        o.id = oid;
        o.userId = user.id;
        o.name = r.name().trim();
        o.email = r.email().trim();
        o.phone = r.phone().trim();
        o.address = r.address().trim();
        o.city = r.city().trim();
        o.house = part(r.house(), 120);
        o.area = part(r.area(), 120);
        o.landmark = part(r.landmark(), 80);
        o.state = pinInfo != null && !pinInfo.state().isBlank() ? pinInfo.state() : r.state().trim(); // the pincode decides the state when we can look it up
        o.pincode = r.pincode().trim();
        o.paymentMethod = r.paymentMethod();
        o.subtotal = total;
        o.discount = discount;
        o.couponCode = couponCode;
        o.couponDiscount = couponOff;
        o.expectedDelivery = dq.etaDate();
        o.delivery = delivery + codFee;
        o.codFee = codFee;
        o.total = grand;
        o.items = lines;
        o.status = "COD".equals(r.paymentMethod()) ? "PLACED" : "PAYMENT_PENDING";
        orders.save(o);
        sendConfirmation(o, dq.etaDate());
        if ("PLACED".equals(o.status)) notifier.order(o.id, "ORDER_CONFIRMED"); // cash on delivery is confirmed straight away; online orders when the payment arrives

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("orderId", o.id);
        res.put("subtotal", total);
        res.put("discount", discount);
        res.put("couponCode", couponCode);
        res.put("couponDiscount", couponOff);
        res.put("delivery", delivery);
        res.put("codFee", codFee);
        res.put("total", grand);
        res.put("method", o.paymentMethod);
        res.put("etaDays", dq.etaDays());
        res.put("etaDate", dq.etaDate());
        if ("ONLINE".equals(o.paymentMethod)) res.put("paymentUrl", payments.createLink(o));
        return res;
    }

    /** Creates a fresh payment link for an online order that has not been paid yet. */
    @PostMapping("/{id}/pay")
    public Map<String, String> pay(@RequestHeader(value = "Authorization", required = false) String ah,
                                   @PathVariable String id) {
        AppUser u = auth.user(ah);
        Order o = orders.findById(id).filter(x -> u.id.equals(x.userId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"ONLINE".equals(o.paymentMethod) || !"PAYMENT_PENDING".equals(o.status)) bad("This order does not need payment");
        return Map.of("paymentUrl", payments.createLink(o));
    }

    /** A customer can cancel their own order until it is shipped, as long as it is not paid yet. Paid orders go through support (refund). */
    @PostMapping("/{id}/cancel")
    @Transactional
    public Map<String, String> cancel(@RequestHeader(value = "Authorization", required = false) String ah, @PathVariable String id) {
        AppUser u = auth.user(ah);
        Order o = orders.findWithLockById(id).filter(x -> u.id.equals(x.userId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"PLACED".equals(o.status) && !"PAYMENT_PENDING".equals(o.status))
            bad("This order can no longer be cancelled here. Please contact us.");
        for (Order.Line l : o.items) toys.findById(l.toyId).ifPresent(t -> stockSvc.change(t, l.color, l.qty, "CANCEL_RESTOCK", o.id, u.email));
        o.status = "CANCELLED";
        o.cancelledAt = java.time.Instant.now();
        orders.save(o);
        return Map.of("status", o.status);
    }

    /** Sends a confirmation email when mail is set up (see application.properties). A mail problem never blocks an order. */
    private void sendConfirmation(Order o, String etaDate) {
        try {
            if (!mailer.configured() || o.email == null) return;
            StringBuilder b = new StringBuilder("Hi " + o.name + ",\n\nThank you for your order " + o.id + " at " + shopName + ".\n\n");
            for (Order.Line l : o.items) b.append(l.qty).append(" x ").append(l.name).append("  Rs ").append(l.price * l.qty).append("\n");
            b.append("\nItems: Rs ").append(o.subtotal);
            if (o.discount > 0) b.append("\nDiscount: -Rs ").append(o.discount).append(o.couponCode != null ? " (coupon " + o.couponCode + ")" : "");
            int shipOnly = o.delivery - o.codFee;
            b.append("\nDelivery: ").append(shipOnly == 0 ? "FREE" : "Rs " + shipOnly);
            if (o.codFee > 0) b.append("\nCash on delivery charge: Rs ").append(o.codFee);
            b.append("\nTotal: Rs ").append(o.total);
            b.append("\nPayment: ").append("COD".equals(o.paymentMethod) ? "Cash on delivery" : "Online (we confirm once the payment is received)");
            b.append("\n\nDeliver to: ").append(o.address).append(", ").append(o.city).append(o.state == null || o.state.isBlank() ? "" : ", " + o.state).append(" ").append(o.pincode);
            b.append("\nExpected delivery by: ").append(java.time.LocalDate.parse(etaDate).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))).append(".\n\nYou can see your order status under My Orders on our website.\n");
            mailer.send(o.email, "Your " + shopName + " order " + o.id, b.toString());
        } catch (Exception ignored) {
            // email is a nice extra: the order itself is already saved
        }
    }

    private static String part(String v, int max) {
        String t = v == null ? "" : v.trim();
        return t.isEmpty() ? null : (t.length() > max ? t.substring(0, max) : t);
    }

    /** The addresses this customer used before (newest first, at most 5, no repeats), so checkout can offer them instead of typing again. */
    @GetMapping("/addresses")
    public List<Map<String, Object>> addresses(@RequestHeader(value = "Authorization", required = false) String ah) {
        AppUser u = auth.user(ah);
        Map<String, Map<String, Object>> seen = new LinkedHashMap<>();
        for (Order o : orders.findByUserIdOrderByCreatedAtDesc(u.id)) {
            if (o.address == null || o.address.isBlank() || o.pincode == null) continue;
            String key = (o.address + "|" + o.pincode).toLowerCase().replaceAll("\\s+", " ").trim();
            if (seen.containsKey(key)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", o.name);
            m.put("phone", o.phone);
            m.put("house", o.house != null && !o.house.isBlank() ? o.house : o.address); // older orders: the whole line goes in the first box
            m.put("area", o.area == null ? "" : o.area);
            m.put("landmark", o.landmark == null ? "" : o.landmark);
            m.put("address", o.address);
            m.put("city", o.city);
            m.put("state", o.state == null ? "" : o.state);
            m.put("pincode", o.pincode);
            seen.put(key, m);
            if (seen.size() >= 5) break;
        }
        return new ArrayList<>(seen.values());
    }

    @GetMapping("/mine")
    public List<Order> mine(@RequestHeader(value = "Authorization", required = false) String ah) {
        return orders.findByUserIdOrderByCreatedAtDesc(auth.user(ah).id);
    }

    private static void require(String v, String regex, String msg) {
        if (v == null || !v.trim().matches(regex)) bad(msg);
    }

    private static void bad(String msg) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
