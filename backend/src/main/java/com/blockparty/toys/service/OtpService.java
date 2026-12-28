package com.blockparty.toys.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-time passwords for mobile numbers.
 *
 * With Twilio keys set, this uses Twilio Verify: Twilio makes the code, sends the SMS, expires it (10 minutes)
 * and limits wrong guesses; we only ask "send" and "is this code right?".
 * Without the keys (local testing) it makes its own 6-digit code, prints it in the backend console and
 * remembers it for 5 minutes, so the whole login flow can be tried without an SMS account.
 */
@Service
public class OtpService {

    private record Pending(String code, long expiresAt, int tries) {}

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final SecureRandom rnd = new SecureRandom();
    private final Map<String, Pending> local = new ConcurrentHashMap<>();
    private final String sid, token, service;
    private final boolean showDev;

    public OtpService(@Value("${twilio.account-sid:}") String sid,
                      @Value("${twilio.auth-token:}") String token,
                      @Value("${twilio.verify-service-sid:}") String service,
                      @Value("${otp.show-dev-code:false}") boolean showDev) {
        this.showDev = showDev;
        this.sid = sid == null ? "" : sid.trim();
        this.token = token == null ? "" : token.trim();
        this.service = service == null ? "" : service.trim();
    }

    /** True when Twilio is set up and real SMS messages are sent. */
    public boolean configured() { return !sid.isEmpty() && !token.isEmpty() && !service.isEmpty(); }

    /** Sends a code to a 10-digit Indian mobile number. Returns the code only in local test mode with otp.show-dev-code=true (so it can be shown on screen), otherwise null. */
    public String send(String phone10) {
        if (!configured()) {
            String code = String.format("%06d", rnd.nextInt(1_000_000));
            if (local.size() > 5000) local.clear();
            local.put(phone10, new Pending(code, System.currentTimeMillis() + 5 * 60_000L, 0));
            System.out.println("OTP for " + phone10 + " (Twilio is not set up, so it is shown here): " + code);
            return showDev ? code : null;
        }
        JsonNode j;
        try {
            j = twilio("/Verifications", "To=" + enc("+91" + phone10) + "&Channel=sms");
        } catch (ResponseStatusException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) { // Twilio does not know this Verify service
                System.out.println("Twilio Verify: service not found. Check TWILIO_VERIFY_SERVICE_SID (it starts with VA) and that it belongs to the same Twilio account as the SID and token.");
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "We could not send the OTP right now. Please try again in a moment.");
            }
            throw e;
        }
        if (!"pending".equals(j.path("status").asText(""))) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The OTP could not be sent. Please try again.");
        return null;
    }

    /** True only when the code is right and has not expired. A wrong code is just false. */
    public boolean check(String phone10, String code) {
        if (!configured()) {
            Pending p = local.get(phone10);
            if (p == null || p.expiresAt() < System.currentTimeMillis()) { local.remove(phone10); return false; }
            if (p.tries() >= 5) { local.remove(phone10); return false; }
            if (!p.code().equals(code)) { local.put(phone10, new Pending(p.code(), p.expiresAt(), p.tries() + 1)); return false; }
            local.remove(phone10); // a code works once
            return true;
        }
        try {
            return "approved".equals(twilio("/VerificationCheck", "To=" + enc("+91" + phone10) + "&Code=" + enc(code)).path("status").asText(""));
        } catch (ResponseStatusException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) return false; // Twilio: expired, already used, or too many tries
            throw e;
        }
    }

    // ---------- Twilio Verify ----------

    private JsonNode twilio(String path, String form) {
        try {
            HttpRequest rq = HttpRequest.newBuilder(URI.create("https://verify.twilio.com/v2/Services/" + service + path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString((sid + ":" + token).getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
            HttpResponse<String> rs = http.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode j = mapper.readTree(rs.body() == null || rs.body().isBlank() ? "{}" : rs.body());
            int sc = rs.statusCode();
            if (sc / 100 == 2) return j;
            if (sc == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "not found");
            if (sc == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many OTP requests for this number. Please try again later.");
            int ec = j.path("code").asInt(0);
            System.out.println("Twilio Verify error " + sc + " (code " + ec + "): " + j.path("message").asText(rs.body()) + hint(ec)); // for you, in the console
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "We could not send the OTP right now. Please try again in a moment.");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "We could not reach the SMS service. Please try again.");
        }
    }

    /** What to check in Twilio for the common errors, printed in the backend console for the shop owner. */
    private static String hint(int code) {
        return switch (code) {
            case 20003 -> "\n  -> Wrong TWILIO_ACCOUNT_SID or TWILIO_AUTH_TOKEN.";
            case 20404 -> "\n  -> TWILIO_VERIFY_SERVICE_SID is wrong or belongs to another Twilio account (it starts with VA).";
            case 21608 -> "\n  -> Twilio trial account: it can only send to numbers verified in the Twilio Console (Phone Numbers > Verified Caller IDs). Verify this number there, or upgrade the account.";
            default -> "\n  -> Open Twilio Console > Monitor > Logs > Errors to see the reason for this failure.";
        };
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
