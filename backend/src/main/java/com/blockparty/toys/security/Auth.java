package com.blockparty.toys.security;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/** Looks up the logged-in user from the "Authorization: Bearer <token>" header. */
@Component
public class Auth {

    private final UserRepository users;

    public Auth(UserRepository users) {
        this.users = users;
    }

    public static String newToken() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Gives the account a fresh token that stops working after 30 days (customers) or 12 hours (staff). */
    public static void issue(AppUser u) {
        u.token = newToken();
        u.tokenExpiresAt = Instant.now().plus("ADMIN".equals(u.role) ? Duration.ofHours(12) : Duration.ofDays(30));
    }

    public AppUser user(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in");
        }
        AppUser u = users.findByToken(header.substring(7))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please log in again"));
        if (u.tokenExpiresAt == null) { // a token from before expiry existed: start its clock now
            u.tokenExpiresAt = Instant.now().plus("ADMIN".equals(u.role) ? Duration.ofHours(12) : Duration.ofDays(30));
            users.save(u);
        } else if (u.tokenExpiresAt.isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your session has expired. Please log in again.");
        }
        return u;
    }

    public AppUser admin(String header) {
        AppUser u = user(header);
        if (!"ADMIN".equals(u.role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin only");
        return u;
    }
}
