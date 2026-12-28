package com.blockparty.toys.payment;

import com.blockparty.toys.model.Order;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.*;

@Component
public class RazorpayGateway implements PaymentGateway {
    private static final String API = "https://api.razorpay.com/v1/payment_links";
    private final RestClient http = RestClient.create();
    private final ObjectMapper mapper = new ObjectMapper();
    @Value("${razorpay.key-id:}") private String keyId;
    @Value("${razorpay.key-secret:}") private String keySecret;
    @Value("${razorpay.webhook-secret:}") private String webhookSecret;

    public String code() { return "razorpay"; }
    public boolean configured() { return !keyId.isBlank() && !keySecret.isBlank() && !webhookSecret.isBlank(); }

    public Link create(Order o, String returnUrl, String notifyUrl) { // the webhook address is set in the Razorpay dashboard
        Map<String, Object> body = Map.of(
            "amount", o.total * 100L, "currency", "INR",
            "reference_id", o.id + "-" + Long.toString(System.currentTimeMillis(), 36),
            "description", "Order " + o.id,
            "customer", Map.of("name", o.name, "email", o.email, "contact", "+91" + o.phone),
            "notify", Map.of("sms", false, "email", false),
            "expire_by", System.currentTimeMillis() / 1000 + 1200,
            "callback_url", returnUrl, "callback_method", "get");
        JsonNode res = http.post().uri(API).headers(h -> h.setBasicAuth(keyId, keySecret))
            .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        return new Link(res.path("short_url").asText(), res.path("id").asText());
    }

    public Optional<Paid> webhook(HttpHeaders headers, String body) throws Exception {
        if (webhookSecret.isBlank()) Signatures.require("", null);
        Signatures.require(HexFormat.of().formatHex(Signatures.hmac(webhookSecret, body)), headers.getFirst("X-Razorpay-Signature"));
        JsonNode root = mapper.readTree(body);
        if (!"payment_link.paid".equals(root.path("event").asText())) return Optional.empty();
        return paid(root.path("payload").path("payment_link").path("entity"));
    }

    public Optional<Paid> status(Order o) {
        JsonNode link = http.get().uri(API + "/{id}", o.paymentRef).headers(h -> h.setBasicAuth(keyId, keySecret))
            .retrieve().body(JsonNode.class);
        return "paid".equals(link.path("status").asText()) ? paid(link) : Optional.empty();
    }

    private Optional<Paid> paid(JsonNode link) {
        return Optional.of(new Paid(Signatures.orderId(link.path("reference_id").asText()), link.path("id").asText(), link.path("amount_paid").asLong() / 100.0));
    }
}
