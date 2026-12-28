package com.blockparty.toys.controller;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.EnquiryRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReturnRequestRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the shop owner needs to look at right now. The admin page asks this every 30 seconds and shows it in the
 * bell, the sidebar badges and a pop-up for a new order. Nothing is stored: it is worked out from the live data.
 */
@RestController
public class AdminNotificationController {

    /** Same limit the dashboard uses for "low stock". */
    private static final int LOW_STOCK = 5;

    private final OrderRepository orders;
    private final ToyRepository toys;
    private final ReturnRequestRepository returns;
    private final EnquiryRepository enquiries;
    private final Auth auth;

    public AdminNotificationController(OrderRepository orders, ToyRepository toys, ReturnRequestRepository returns,
                                       EnquiryRepository enquiries, Auth auth) {
        this.orders = orders;
        this.toys = toys;
        this.returns = returns;
        this.enquiries = enquiries;
        this.auth = auth;
    }

    @GetMapping("/api/admin/notifications")
    public Map<String, Object> notifications(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        // paid online, or cash on delivery, and not shipped yet: these are the orders waiting for the owner
        List<String> waiting = List.of("PAID", "PLACED");
        List<Map<String, Object>> newOrders = new ArrayList<>();
        for (Order o : orders.findTop20ByStatusInOrderByCreatedAtDesc(waiting)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.id);
            m.put("name", o.name);
            m.put("total", o.total);
            m.put("paymentMethod", o.paymentMethod);
            m.put("createdAt", o.createdAt == null ? "" : o.createdAt.toString());
            newOrders.add(m);
        }
        List<Map<String, Object>> out = new ArrayList<>(), low = new ArrayList<>();
        for (Toy t : toys.findByActiveTrueAndStockLessThanEqualOrderByStockAsc(LOW_STOCK)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id);
            m.put("name", t.name);
            m.put("stock", t.stock);
            (t.stock <= 0 ? out : low).add(m);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("newOrders", newOrders);
        r.put("newOrdersCount", orders.countByStatusIn(waiting));
        r.put("outOfStock", out);
        r.put("lowStock", low);
        r.put("returnsPending", returns.countByStatus("REQUESTED"));
        r.put("enquiriesNew", enquiries.countByStatus("NEW"));
        return r;
    }
}
