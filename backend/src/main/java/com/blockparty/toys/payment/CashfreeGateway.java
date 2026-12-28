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
import java.time.*;
import java.time.temporal.ChronoUnit;

@Component
public class CashfreeGateway implements PaymentGateway {
    private final RestClient http = RestClient.create();
    private final ObjectMapper mapper = new ObjectMapper();
    @Value("${cashfree.app-id:}") private String appId;
    @Value("${cashfree.secret-key:}") private String secretKey;
    @Value("${cashfree.api-url:https://sandbox.cashfree.com/pg}") private String apiUrl;

    public String code() { return "cashfree"; }
    public boolean configured() { return !appId.isBlank() && !secretKey.isBlank(); }

    private void keys(HttpHeaders h) {
        h.set("x-api-version", "2023-08-01");
        h.set("x-client-id", appId);
        h.set("x-client-secret", secretKey);
    }

    public Link create(Order o, String returnUrl, String notifyUrl) {
        String id = o.id + "-" + Long.toString(System.currentTimeMillis(), 36);
        Map<String, Object> body = Map.of(
            "link_id", id, "link_amount", o.total, "link_currency", "INR", "link_purpose", "Order " + o.id,
            "customer_details", Map.of("customer_name", o.name, "customer_email", o.email, "customer_phone", o.phone),
            "link_notify", Map.of("send_sms", false, "send_email", false),
            "link_expiry_time", OffsetDateTime.now(ZoneOffset.ofHoursMinutes(5, 30)).plusMinutes(20).truncatedTo(ChronoUnit.SECONDS).toString(),
            "link_meta", Map.of("return_url", returnUrl, "notify_url", notifyUrl));
        JsonNode res = http.post().uri(apiUrl + "/links").headers(this::keys)
            .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
        return new Link(res.path("link_url").asText(), id);
    }

    public Optional<Paid> webhook(HttpHeaders headers, String body) throws Exception {
        String time = headers.getFirst("x-webhook-timestamp");
        if (!configured() || time == null) Signatures.require("", null);
        Signatures.require(Base64.getEncoder().encodeToString(Signatures.hmac(secretKey, time + body)), headers.getFirst("x-webhook-signature"));
        JsonNode root = mapper.readTree(body);
        if (!"PAYMENT_LINK_EVENT".equals(root.path("type").asText())) return Optional.empty();
        return paid(root.path("data"));
    }

    public Optional<Paid> status(Order o) {
        return paid(http.get().uri(apiUrl + "/links/{id}", o.paymentRef).headers(this::keys).retrieve().body(JsonNode.class));
    }

    private Optional<Paid> paid(JsonNode link) {
        if (!"PAID".equals(link.path("link_status").asText())) return Optional.empty();
        String id = link.path("link_id").asText();
        return Optional.of(new Paid(Signatures.orderId(id), id, link.path("link_amount_paid").asDouble()));
    }
}
