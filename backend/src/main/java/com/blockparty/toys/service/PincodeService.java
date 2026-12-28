package com.blockparty.toys.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Looks up an Indian pincode (city/district and state) at the free India Post pincode service, so the checkout can
 * fill the city and state and catch a pincode that does not exist.
 * If that service is down or slow the answer is "unknown" and checkout carries on: a lookup problem never blocks an order.
 */
@Service
public class PincodeService {

    /** valid=false means the pincode really does not exist. */
    public record Info(boolean valid, String city, String state) {}

    private record Cached(Info info, long at) {}

    private static final long KEEP_MS = 24L * 3600 * 1000;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ConcurrentHashMap<String, Cached> cache = new ConcurrentHashMap<>();

    /** The pincode's details, or null when we could not find out (service down, bad answer). */
    public Info lookup(String pin) {
        if (pin == null || !pin.matches("\\d{6}")) return null;
        Cached c = cache.get(pin);
        if (c != null && System.currentTimeMillis() - c.at() < KEEP_MS) return c.info();
        try {
            HttpRequest rq = HttpRequest.newBuilder(URI.create("https://api.postalpincode.in/pincode/" + pin))
                .timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> rs = http.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (rs.statusCode() / 100 != 2) return null;
            JsonNode root = mapper.readTree(rs.body());
            JsonNode first = root.isArray() && root.size() > 0 ? root.get(0) : null;
            if (first == null) return null;
            JsonNode offices = first.path("PostOffice");
            Info info;
            if (offices.isArray() && offices.size() > 0) {
                JsonNode po = offices.get(0);
                info = new Info(true, po.path("District").asText(""), po.path("State").asText(""));
            } else if ("Error".equalsIgnoreCase(first.path("Status").asText(""))) {
                info = new Info(false, "", ""); // "No records found": the pincode does not exist
            } else {
                return null;
            }
            if (cache.size() > 5000) cache.clear();
            cache.put(pin, new Cached(info, System.currentTimeMillis()));
            return info;
        } catch (Exception e) {
            return null;
        }
    }
}
