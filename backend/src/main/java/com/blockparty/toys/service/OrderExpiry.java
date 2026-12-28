package com.blockparty.toys.service;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ToyRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

/** Cancels online orders that were never paid and puts their toys back in stock. */
@Service
public class OrderExpiry {
    private final OrderRepository orders;
    private final ToyRepository toys;
    private final StockService stock;
    private final TransactionTemplate tx;
    private final PaymentService payments;

    @Value("${orders.unpaid-minutes:60}") private long minutes;

    public OrderExpiry(OrderRepository orders, ToyRepository toys, StockService stock, TransactionTemplate tx, PaymentService payments) {
        this.payments = payments;
        this.orders = orders;
        this.toys = toys;
        this.stock = stock;
        this.tx = tx;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void cancelUnpaid() {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(minutes));
        for (Order old : orders.findByStatusAndCreatedAtBefore("PAYMENT_PENDING", cutoff)) {
            try {
                var g = payments.gateway(old.gateway);
                if (g == null || !g.configured()) continue; // cannot check with the gateway, so leave it pending
                var paid = g.status(old); // ask before cancelling, in case the webhook was missed
                tx.executeWithoutResult(s -> paid.ifPresentOrElse(payments::record, () -> cancel(old.id)));
            } catch (Exception e) { // one bad order must not stop the rest; it is retried next run
                org.slf4j.LoggerFactory.getLogger(OrderExpiry.class).warn("Could not expire order {}", old.id, e);
            }
        }
    }

    private void cancel(String id) {
        Order o = orders.findWithLockById(id).orElse(null);
        if (o == null || !"PAYMENT_PENDING".equals(o.status)) return;
        for (Order.Line l : o.items) toys.findById(l.toyId).ifPresent(t -> stock.change(t, l.color, l.qty, "CANCEL_RESTOCK", o.id, "auto-expiry"));
        o.status = "CANCELLED";
        o.cancelledAt = Instant.now();
        orders.save(o);
    }
}
