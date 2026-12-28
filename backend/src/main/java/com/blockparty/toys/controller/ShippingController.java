package com.blockparty.toys.controller;

import com.blockparty.toys.client.Shiprocket;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.ShippingService;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Admin shipping actions (rates, ship, label, refresh, cancel) and the courier's tracking webhook. */
@RestController
public class ShippingController {

    private final ShippingService shipping;
    private final OrderRepository orders;
    private final Auth auth;
    private final String webhookToken;

    public ShippingController(ShippingService shipping, OrderRepository orders, Auth auth,
                              @Value("${shiprocket.webhook-token:}") String webhookToken) {
        this.shipping = shipping;
        this.orders = orders;
        this.auth = auth;
        this.webhookToken = webhookToken == null ? "" : webhookToken;
    }

    private Order order(String id) {
        return orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    /** Is courier shipping set up? The admin screen uses this to show or hide the shipping box. */
    @GetMapping("/api/admin/shipping/status")
    public Map<String, Object> status(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return Map.of("configured", shipping.configured());
    }

    /** Price and delivery days of every courier for this order's pincode and weight. */
    @GetMapping("/api/admin/shipping/orders/{id}/rates")
    public Map<String, Object> rates(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        Order o = order(id);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Shiprocket.Courier c : shipping.rates(o)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.id());
            m.put("name", c.name());
            m.put("surface", c.surface());
            m.put("price", Math.round(c.rate() * 100) / 100.0);
            m.put("days", c.days());
            m.put("etd", c.etd());
            m.put("rating", c.rating());
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("weightKg", shipping.weightKg(o));
        out.put("cod", "COD".equals(o.paymentMethod));
        out.put("couriers", list);
        return out;
    }

    /** Books the parcel. Body: {"courierId": 12} to choose one, or {"strategy": "cheapest"} / {"strategy": "fastest"}. */
    @PostMapping("/api/admin/shipping/orders/{id}/ship")
    public Map<String, Object> ship(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id,
                                    @RequestBody(required = false) Map<String, Object> body) {
        auth.admin(h);
        Integer courierId = null;
        if (body != null && body.get("courierId") != null) {
            try { courierId = Integer.valueOf(String.valueOf(body.get("courierId"))); }
            catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bad courier"); }
        }
        String strategy = body == null ? "cheapest" : String.valueOf(body.getOrDefault("strategy", "cheapest"));
        return shipping.ship(id, courierId, strategy);
    }

    @PostMapping("/api/admin/shipping/orders/{id}/pickup")
    public Map<String, Object> pickup(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        return shipping.schedulePickup(id);
    }

    @PostMapping("/api/admin/shipping/orders/{id}/label")
    public Map<String, Object> label(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        return Map.of("url", shipping.label(id));
    }

    @PostMapping("/api/admin/shipping/orders/{id}/refresh")
    public Map<String, Object> refresh(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        return shipping.refresh(id);
    }

    @PostMapping("/api/admin/shipping/orders/{id}/cancel")
    public Map<String, Object> cancel(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable String id) {
        auth.admin(h);
        shipping.cancelShipment(id);
        return Map.of("ok", true);
    }

    /**
     * Shiprocket calls this when a parcel moves. Set the same secret in Shiprocket (Settings > API > Webhooks, "x-api-key")
     * and in SHIPROCKET_WEBHOOK_TOKEN. Without a secret nothing is accepted. The path avoids the word "shiprocket" on purpose:
     * Shiprocket does not accept webhook URLs that contain it.
     */
    @PostMapping("/api/shipping/track-hook")
    public Map<String, Object> hook(@RequestHeader(value = "x-api-key", required = false) String key, @RequestBody JsonNode body) {
        if (webhookToken.isEmpty()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Webhook is not set up");
        byte[] a = (key == null ? "" : key).getBytes(StandardCharsets.UTF_8), b = webhookToken.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(a, b)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad key");
        String awb = body.path("awb").asText("");
        String status = body.path("current_status").asText(body.path("shipment_status").asText(""));
        if (awb.isEmpty()) return Map.of("ok", true); // e.g. the panel's test ping
        shipping.byAwb(awb).ifPresent(o -> shipping.applyTracking(o.id, status, ""));
        return Map.of("ok", true);
    }
}
