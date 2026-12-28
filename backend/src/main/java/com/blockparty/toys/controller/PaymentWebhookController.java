package com.blockparty.toys.controller;

import com.blockparty.toys.service.PaymentService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

/** One webhook address per gateway: /api/payments/{name}/webhook */
@RestController
public class PaymentWebhookController {
    private final PaymentService payments;

    public PaymentWebhookController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/api/payments/{code}/webhook")
    @Transactional
    public Map<String, String> hook(@PathVariable String code, @RequestHeader HttpHeaders headers,
                                    @RequestBody String body) throws Exception {
        var g = payments.gateway(code);
        if (g == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown gateway");
        g.webhook(headers, body).ifPresent(payments::record);
        return Map.of("status", "ok");
    }

    @PostMapping("/api/payments/razorpay-webhook") // the address already saved in your Razorpay dashboard
    @Transactional
    public Map<String, String> razorpay(@RequestHeader HttpHeaders headers, @RequestBody String body) throws Exception {
        return hook("razorpay", headers, body);
    }
}
