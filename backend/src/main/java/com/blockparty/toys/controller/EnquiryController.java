package com.blockparty.toys.controller;

import com.blockparty.toys.model.Enquiry;
import com.blockparty.toys.repository.EnquiryRepository;
import com.blockparty.toys.security.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Public contact form and bulk enquiry form. Messages are saved and shown in the admin page. */
@RestController
@RequestMapping("/api/enquiries")
public class EnquiryController {

    public record Req(String type, String name, String phone, String email, String company, String message) {}

    private final EnquiryRepository repo;
    private final RateLimiter limiter;

    public EnquiryController(EnquiryRepository repo, RateLimiter limiter) {
        this.repo = repo;
        this.limiter = limiter;
    }

    @PostMapping
    public Map<String, String> create(@RequestBody Req r, HttpServletRequest req) {
        String key = "enq:" + req.getRemoteAddr();
        if (limiter.blocked(key, 5, 3_600_000L)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many messages. Please try again later.");
        }
        if (r.name() == null || r.name().trim().length() < 2) bad("Enter your name");
        boolean hasPhone = r.phone() != null && !r.phone().isBlank();
        boolean hasEmail = r.email() != null && !r.email().isBlank();
        if (!hasPhone && !hasEmail) bad("Enter a mobile number or an email so we can reach you");
        if (hasPhone && !r.phone().trim().matches("[6-9]\\d{9}")) bad("Enter a 10-digit mobile number");
        if (hasEmail && !r.email().trim().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) bad("Enter a valid email");
        if (r.message() == null || r.message().trim().length() < 5) bad("Please write a short message");
        limiter.hit(key);
        Enquiry e = new Enquiry();
        e.type = "BULK".equals(r.type()) ? "BULK" : "CONTACT";
        e.name = cut(r.name(), 80);
        e.phone = hasPhone ? r.phone().trim() : "";
        e.email = hasEmail ? cut(r.email(), 120) : "";
        e.company = r.company() == null ? "" : cut(r.company(), 120);
        e.message = cut(r.message(), 2000);
        repo.save(e);
        return Map.of("message", "Thank you! We have received your message and will contact you soon.");
    }

    private static String cut(String s, int n) { s = s.trim(); return s.length() > n ? s.substring(0, n) : s; }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
