package com.blockparty.toys.service;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.payment.PaymentGateway;
import com.blockparty.toys.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.*;

/** Picks the gateway and records payments. Checkout only talks to this class. */
@Service
public class PaymentService {
    private final Map<String, PaymentGateway> gateways = new HashMap<>();
    private final OrderRepository orders;
    private final NotifyService notifier;
    private final String active;
    @Value("${app.base-url:http://localhost:8080}") private String baseUrl;

    public PaymentService(List<PaymentGateway> list, OrderRepository orders, NotifyService notifier,
                          @Value("${payment.provider:razorpay}") String provider) {
        list.forEach(g -> gateways.put(g.code(), g));
        this.orders = orders;
        this.notifier = notifier;
        this.active = provider.trim().toLowerCase(Locale.ROOT);
        if (!gateways.containsKey(active)) throw new IllegalStateException("Unknown PAYMENT_PROVIDER: " + provider);
    }

    /** New payments use the active gateway. Without its keys you get a demo link. */
    public String createLink(Order o) {
        PaymentGateway g = gateways.get(active);
        if (!g.configured()) return baseUrl + "/?order=" + o.id + "&demo=1";
        var link = g.create(o, baseUrl + "/?order=" + o.id + "&pay=1", baseUrl + "/api/payments/" + active + "/webhook");
        o.gateway = active;
        o.paymentRef = link.ref();
        orders.save(o);
        return link.url();
    }

    /** Old orders keep using the gateway they started with, even after you switch. */
    public PaymentGateway gateway(String code) {
        return code == null ? null : gateways.get(code);
    }

    /** Call inside a transaction. Safe to call twice for the same payment. */
    public void record(PaymentGateway.Paid p) {
        Order o = orders.findWithLockById(p.orderId()).orElse(null);
        if (o == null) return;
        if ("PAYMENT_PENDING".equals(o.status) && p.rupees() >= o.total) {
            o.status = "PAID";
            o.paidRef = p.ref();
            notifier.order(o.id, "ORDER_CONFIRMED");
        } else if ("CANCELLED".equals(o.status) || (o.paidRef != null && !o.paidRef.equals(p.ref()))) {
            o.refundDue = true; // paid after cancelling, or paid twice
        }
        orders.save(o);
    }
}
