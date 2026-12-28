package com.blockparty.toys.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Thin client for the Shiprocket "external" API. Shiprocket is a shipping aggregator: one account, one API,
 * and it books the parcel with whichever courier you pick (Delhivery, Xpressbees, Ecom Express/Ekart, DTDC,
 * Blue Dart surface/air, Shadowfax ... the list depends on what is enabled on your Shiprocket account).
 * Nothing here knows about orders; see ShippingService for that.
 */
@Component
public class Shiprocket {

    private static final String BASE = "https://apiv2.shiprocket.in/v1/external";

    /** One courier option for a parcel. */
    public record Courier(int id, String name, double rate, double freight, double codCharge,
                          String etd, int days, boolean surface, double rating) {}

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String email;
    private final String password;
    private String token;
    private Instant tokenAt;

    public Shiprocket(@Value("${shiprocket.email:}") String email, @Value("${shiprocket.password:}") String password) {
        this.email = email == null ? "" : email.trim();
        this.password = password == null ? "" : password;
    }

    public boolean configured() { return !email.isEmpty() && !password.isEmpty(); }

    // ---------- login (the token lives 10 days; we renew after 9 or when Shiprocket says 401) ----------

    private synchronized String token(boolean force) {
        if (!force && token != null && tokenAt != null && tokenAt.isAfter(Instant.now().minus(Duration.ofDays(9)))) return token;
        if (!configured()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Shipping is not set up yet (add the Shiprocket email and password)");
        try {
            String body = mapper.writeValueAsString(Map.of("email", email, "password", password));
            HttpRequest rq = HttpRequest.newBuilder(URI.create(BASE + "/auth/login")).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> rs = http.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode j = parse(rs.body());
            String t = j.path("token").asText("");
            if (rs.statusCode() / 100 != 2 || t.isEmpty())
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Shiprocket login failed: " + message(j, "check the API user email and password"));
            token = t;
            tokenAt = Instant.now();
            return token;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach Shiprocket: " + e.getMessage());
        }
    }

    // ---------- plumbing ----------

    private JsonNode parse(String body) {
        try { return mapper.readTree(body == null || body.isBlank() ? "{}" : body); } catch (Exception e) { return mapper.createObjectNode(); }
    }

    /** Shiprocket's error text: "message" plus the field errors, when there are any. */
    private static String message(JsonNode j, String fallback) {
        StringBuilder b = new StringBuilder(j.path("message").asText(""));
        JsonNode errs = j.path("errors");
        if (errs.isObject()) errs.fields().forEachRemaining(e -> b.append(b.length() > 0 ? "; " : "").append(e.getKey()).append(": ").append(e.getValue().isArray() && e.getValue().size() > 0 ? e.getValue().get(0).asText() : e.getValue().asText()));
        return b.length() == 0 ? fallback : b.toString();
    }

    private JsonNode call(String method, String path, Object body) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + token(attempt > 0)).header("Content-Type", "application/json");
                if ("GET".equals(method)) b.GET();
                else b.method(method, HttpRequest.BodyPublishers.ofString(body == null ? "{}" : mapper.writeValueAsString(body)));
                HttpResponse<String> rs = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (rs.statusCode() == 401 && attempt == 0) continue; // token expired: log in again and retry once
                JsonNode j = parse(rs.body());
                if (rs.statusCode() == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND, message(j, "Not found at Shiprocket"));
                if (rs.statusCode() / 100 != 2) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Shiprocket: " + message(j, "HTTP " + rs.statusCode()));
                return j;
            } catch (ResponseStatusException e) {
                throw e;
            } catch (Exception e) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach Shiprocket: " + e.getMessage());
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Shiprocket rejected the login token");
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    // ---------- price and availability ----------

    /** Every courier that can take this parcel with its price, delivery days and rating. Empty when nobody serves the pincode. */
    public List<Courier> rates(String pickupPin, String deliveryPin, double weightKg, boolean cod) { return rates(pickupPin, deliveryPin, weightKg, cod, 0); }

    /** Same, with the order value (the courier's cash-on-delivery charge depends on it). */
    public List<Courier> rates(String pickupPin, String deliveryPin, double weightKg, boolean cod, int declaredValue) {
        JsonNode j;
        try {
            j = call("GET", "/courier/serviceability/?pickup_postcode=" + enc(pickupPin) + "&delivery_postcode=" + enc(deliveryPin)
                + "&weight=" + weightKg + "&cod=" + (cod ? 1 : 0) + (declaredValue > 0 ? "&declared_value=" + declaredValue : ""), null);
        } catch (ResponseStatusException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) return List.of(); // "no courier serviceable"
            throw e;
        }
        List<Courier> out = new ArrayList<>();
        for (JsonNode c : j.path("data").path("available_courier_companies")) {
            double rate = c.path("rate").asDouble(c.path("freight_charge").asDouble(0));
            if (c.path("courier_company_id").isMissingNode() || rate <= 0) continue;
            int days = (int) Math.round(c.path("estimated_delivery_days").asDouble(0));
            out.add(new Courier(c.path("courier_company_id").asInt(), c.path("courier_name").asText("Courier"), rate,
                c.path("freight_charge").asDouble(rate), c.path("cod_charges").asDouble(0), c.path("etd").asText(""), days,
                isSurface(c), c.path("rating").asDouble(0)));
        }
        return out;
    }

    private static boolean isSurface(JsonNode c) {
        if (c.has("is_surface")) return c.path("is_surface").asBoolean(true);
        String mode = c.path("mode").asText("");
        return !(mode.equalsIgnoreCase("air") || mode.equals("1") || c.path("courier_name").asText("").toLowerCase().contains(" air"));
    }

    /** City and state of a pincode, or null when Shiprocket cannot say. */
    public String[] locality(String pin) {
        try {
            JsonNode d = call("GET", "/open/postcode/details?postcode=" + enc(pin), null).path("postcode_details");
            String city = d.path("city").asText(""), state = d.path("state").asText("");
            return state.isEmpty() ? null : new String[]{city, state};
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- booking ----------

    /** Creates the order at Shiprocket. The answer holds order_id and shipment_id. */
    public JsonNode createOrder(Map<String, Object> payload) { return call("POST", "/orders/create/adhoc", payload); }

    /** Books the courier and returns its AWB (tracking number). courierId is optional: without it Shiprocket's own priority decides. */
    public JsonNode assignAwb(long shipmentId, Integer courierId) {
        Map<String, Object> b = new java.util.LinkedHashMap<>();
        b.put("shipment_id", shipmentId);
        if (courierId != null) b.put("courier_id", courierId);
        return call("POST", "/courier/assign/awb", b);
    }

    public JsonNode pickup(long shipmentId) { return call("POST", "/courier/generate/pickup", Map.of("shipment_id", List.of(shipmentId))); }

    public String label(long shipmentId) {
        return call("POST", "/courier/generate/label", Map.of("shipment_id", List.of(shipmentId))).path("label_url").asText("");
    }

    public JsonNode track(String awb) { return call("GET", "/courier/track/awb/" + enc(awb), null); }

    public void cancel(long srOrderId) { call("POST", "/orders/cancel", Map.of("ids", List.of(srOrderId))); }
}
