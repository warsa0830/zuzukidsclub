package com.blockparty.toys.controller;

import com.blockparty.toys.client.Shiprocket;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.DeliveryService;
import com.blockparty.toys.service.ShippingService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Delivery date and charge for a pincode (shown on product pages, the bag and checkout) plus an admin tool to see the courier's own prices. */
@RestController
public class DeliveryController {

    private final DeliveryService delivery;
    private final ShippingService shipping;
    private final Auth auth;

    public DeliveryController(DeliveryService delivery, ShippingService shipping, Auth auth) {
        this.delivery = delivery;
        this.shipping = shipping;
        this.auth = auth;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    /** items = "12:2,15:1" (toy id : quantity). Empty = one typical toy, which is what product pages use. */
    private double weightOf(String items) {
        List<Order.Line> lines = new ArrayList<>();
        if (items != null && !items.isBlank()) {
            for (String part : items.split(",")) {
                String[] kv = part.split(":");
                if (kv.length != 2 || lines.size() >= 30) continue;
                try {
                    Order.Line l = new Order.Line();
                    l.toyId = Long.parseLong(kv[0].trim());
                    l.qty = Math.max(1, Math.min(OrderController.MAX_PER_TOY, Integer.parseInt(kv[1].trim())));
                    lines.add(l);
                } catch (NumberFormatException ignored) { }
            }
        }
        if (lines.isEmpty()) { Order.Line l = new Order.Line(); l.toyId = 0L; l.qty = 1; lines.add(l); }
        return shipping.weightKg(lines);
    }

    @GetMapping("/api/delivery-fee")
    public Map<String, Object> deliveryFee(@RequestParam String pincode, @RequestParam(required = false) String items,
                                           @RequestParam(defaultValue = "false") boolean cod, @RequestParam(defaultValue = "0") int value) {
        if (!pincode.matches("\\d{6}")) bad("Enter a 6-digit pincode");
        DeliveryService.Result r = delivery.quote(pincode, weightOf(items), cod, value);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pincode", pincode);
        m.put("serviceable", r.serviceable());
        m.put("fee", r.fee());
        m.put("etaDays", r.etaDays());
        m.put("etaDate", r.etaDate());
        m.put("live", r.live());
        if (cod) { m.put("codAvailable", r.codAvailable()); m.put("codFee", r.codFee()); } // only asked for at checkout
        return m;
    }

    /** Admin: what the courier says for a pincode and parcel weight, and what the customer would be shown and charged. */
    @GetMapping("/api/admin/shipping/estimate")
    public Map<String, Object> estimate(@RequestHeader(value = "Authorization", required = false) String h, @RequestParam String pincode, @RequestParam(defaultValue = "0.7") double weightKg, @RequestParam(defaultValue = "1000") int value) {
        auth.admin(h);
        if (!pincode.matches("\\d{6}")) bad("Enter a 6-digit pincode");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configured", shipping.configured());
        List<Shiprocket.Courier> list = delivery.couriers(pincode, weightKg);
        List<Shiprocket.Courier> codList = delivery.couriers(pincode, weightKg, true, value);
        Map<Integer, Shiprocket.Courier> codById = new HashMap<>();
        if (codList != null) for (Shiprocket.Courier cc : codList) codById.put(cc.id(), cc);
        out.put("codReachable", codList != null);
        out.put("courierReachable", list != null);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (list != null) {
            list.sort(Comparator.comparingDouble(Shiprocket.Courier::rate));
            for (Shiprocket.Courier c : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", c.name());
                m.put("freight", Math.round(c.freight() * 100) / 100.0);
                m.put("days", c.days());
                m.put("etd", c.etd());
                m.put("customerPays", delivery.customerFee(c));
                Shiprocket.Courier cc = codById.get(c.id());
                m.put("codOffered", cc != null);
                m.put("codCharge", cc == null ? null : Math.round(cc.codCharge() * 100) / 100.0);
                m.put("customerCodPays", cc == null ? null : delivery.customerCodFee(cc));
                rows.add(m);
            }
        }
        out.put("couriers", rows);
        DeliveryService.Result r = delivery.quote(pincode, weightKg, true, value);
        out.put("shownFee", r.fee());
        out.put("codAvailable", r.codAvailable());
        out.put("shownCodFee", r.codFee());
        out.put("shownDate", r.etaDate());
        out.put("live", r.live());
        return out;
    }
}
