package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.PasswordReset;
import com.blockparty.toys.repository.PasswordResetRepository;
import com.blockparty.toys.repository.UserRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.security.RateLimiter;
import com.blockparty.toys.service.MailService;
import com.blockparty.toys.service.OtpService;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final BCryptPasswordEncoder ENC = new BCryptPasswordEncoder();

    public record Reg(String name, String email, String phone, String password, String otp) {}
    public record OtpSend(String phone, String purpose) {} // purpose: "login" or "register"
    public record OtpLogin(String phone, String code) {}
    public record Login(String login, String email, String password) {} // "login" = email or mobile
    public record AdminLogin(String email, String password) {}
    public record AdminReg(String name, String email, String phone, String password) {}
    public record Forgot(String email) {}
    public record Reset(String token, String password) {}

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final Auth auth;
    private final MailService mailer;
    private final RateLimiter limiter;
    private final OtpService otp;

    @Value("${app.base-url}") private String baseUrl;

    public AuthController(UserRepository users, PasswordResetRepository resets, Auth auth, MailService mailer, RateLimiter limiter, OtpService otp) {
        this.otp = otp;
        this.users = users;
        this.resets = resets;
        this.auth = auth;
        this.mailer = mailer;
        this.limiter = limiter;
    }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Reg r, HttpServletRequest req) {
        limit("reg:" + req.getRemoteAddr(), 10, 3_600_000L); // 10 sign-ups per hour per address
        if (r.name() == null || r.name().trim().length() < 2) bad("Enter your name");
        String email = clean(r.email());
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) bad("Enter a valid email");
        String ph = phone10(r.phone());
        if (ph == null) bad("Enter a valid 10-digit mobile number");
        if (r.password() == null || r.password().length() < 6) bad("Password must be at least 6 characters");
        if (users.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This email is already registered. Please log in.");
        if (users.findFirstByPhone(ph).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This mobile number is already registered. Please log in.");
        checkOtp(ph, r.otp(), req); // the number must be proven with an OTP before the account exists
        AppUser u = new AppUser();
        u.name = r.name().trim();
        u.email = email;
        u.phone = ph;
        u.phoneVerified = true;
        u.passwordHash = ENC.encode(r.password());
        u.role = "CUSTOMER"; // admins are never created from the public form
        Auth.issue(u);
        return session(users.save(u));
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Login r, HttpServletRequest req) {
        String idf = r.login() != null && !r.login().isBlank() ? r.login() : r.email(); // email or mobile number
        String norm = phone10(idf) != null ? phone10(idf) : clean(idf);
        String ip = req.getRemoteAddr();
        String byId = "login:" + ip + ":" + norm;
        String byIp = "loginip:" + ip;
        if (limiter.blocked(byId, 5, 900_000L) || limiter.blocked(byIp, 20, 900_000L)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Please try again in 15 minutes.");
        }
        AppUser u = find(idf);
        if (u == null || r.password() == null || !ENC.matches(r.password(), u.passwordHash)) {
            limiter.hit(byId);
            limiter.hit(byIp);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email, mobile number or password");
        }
        limiter.clear(byId);
        if (u.token == null || u.tokenExpiresAt == null || u.tokenExpiresAt.isBefore(Instant.now())) { Auth.issue(u); users.save(u); } // tokens expire: 30 days
        return session(u);
    }

    // ---------- mobile number OTP ----------

    /** Sends an OTP. For "login" the number must already have an account, for "register" it must be new (so no SMS is wasted). */
    @PostMapping("/otp/send")
    public Map<String, Object> otpSend(@RequestBody OtpSend r, HttpServletRequest req) {
        String ph = phone10(r.phone());
        if (ph == null) bad("Enter a valid 10-digit mobile number");
        boolean login = "login".equals(r.purpose());
        if (!login && !"register".equals(r.purpose())) bad("Bad request");
        limit("otpip:" + req.getRemoteAddr(), 15, 3_600_000L); // per address per hour
        boolean exists = users.findFirstByPhone(ph).isPresent();
        if (login && !exists) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No account with this mobile number. Please register first.");
        if (!login && exists) throw new ResponseStatusException(HttpStatus.CONFLICT, "This mobile number is already registered. Please log in.");
        if (limiter.blocked("otpgap:" + ph, 1, 30_000L)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait 30 seconds before asking for another OTP.");
        limit("otpphone:" + ph, 5, 3_600_000L); // 5 OTPs per number per hour
        limiter.hit("otpgap:" + ph);
        String devCode = otp.send(ph);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sent", true);
        if (devCode != null) out.put("devCode", devCode); // local testing only (otp.show-dev-code=true and Twilio not set up)
        out.put("dev", !otp.configured()); // true = SMS is not set up, the code is in the backend console
        return out;
    }

    /** Log in with mobile number + OTP. Staff accounts must use the admin sign-in. */
    @PostMapping("/otp/login")
    public Map<String, Object> otpLogin(@RequestBody OtpLogin r, HttpServletRequest req) {
        String ph = phone10(r.phone());
        if (ph == null) bad("Enter a valid 10-digit mobile number");
        checkOtp(ph, r.code(), req);
        AppUser u = users.findFirstByPhone(ph).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No account with this mobile number. Please register first."));
        if ("ADMIN".equals(u.role)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff accounts must use the Admin sign-in.");
        u.phoneVerified = true;
        if (u.token == null || u.tokenExpiresAt == null || u.tokenExpiresAt.isBefore(Instant.now())) Auth.issue(u);
        return session(users.save(u));
    }

    /** Wrong guesses are counted per number and per address; 5 wrong codes lock that number for 15 minutes. */
    private void checkOtp(String ph, String code, HttpServletRequest req) {
        String byPhone = "otpfail:" + ph, byIp = "otpfailip:" + req.getRemoteAddr();
        if (limiter.blocked(byPhone, 5, 900_000L) || limiter.blocked(byIp, 20, 900_000L))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many wrong codes. Please try again in 15 minutes.");
        String c = code == null ? "" : code.trim();
        if (!c.matches("\\d{4,8}") || !otp.check(ph, c)) {
            limiter.hit(byPhone);
            limiter.hit(byIp);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong or expired OTP. Please check the code or ask for a new one.");
        }
        limiter.clear(byPhone);
    }

    /** Separate login for shop staff. Only ADMIN accounts can sign in here, and every sign-in issues a fresh token. */
    @PostMapping("/admin-login")
    public Map<String, Object> adminLogin(@RequestBody AdminLogin r, HttpServletRequest req) {
        String key = "adminlogin:" + req.getRemoteAddr();
        if (limiter.blocked(key, 5, 900_000L)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Please try again in 15 minutes.");
        }
        AppUser u = users.findByEmail(clean(r.email())).orElse(null);
        boolean passwordOk = u != null && r.password() != null && ENC.matches(r.password(), u.passwordHash);
        if (passwordOk && "ADMIN_PENDING".equals(u.role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your admin request is still waiting for approval by an existing admin.");
        }
        if (!passwordOk || !"ADMIN".equals(u.role)) {
            limiter.hit(key);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
        }
        limiter.clear(key);
        Auth.issue(u);
        users.save(u);
        return session(u);
    }

    /** A new staff member asks for admin access. They cannot use it until an existing admin approves them. */
    @PostMapping("/admin-register")
    public Map<String, String> adminRegister(@RequestBody AdminReg r, HttpServletRequest req) {
        limit("adminreg:" + req.getRemoteAddr(), 3, 3_600_000L); // 3 requests per hour per address
        if (r.name() == null || r.name().trim().length() < 2) bad("Enter your name");
        String email = clean(r.email());
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) bad("Enter a valid email");
        String ph = "";
        if (r.phone() != null && !r.phone().isBlank()) {
            ph = phone10(r.phone());
            if (ph == null) bad("Enter a valid 10-digit mobile number");
            if (users.findFirstByPhone(ph).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This mobile number is already registered.");
        }
        if (r.password() == null || r.password().length() < 8) bad("Password must be at least 8 characters");
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This email already has an account. Ask an existing admin to make you an admin.");
        }
        AppUser u = new AppUser();
        u.name = r.name().trim();
        u.email = email;
        u.phone = ph;
        u.passwordHash = ENC.encode(r.password());
        u.role = "ADMIN_PENDING"; // no admin access until an admin approves
        Auth.issue(u);
        users.save(u);
        return Map.of("message", "Request sent. An existing admin will verify you and approve your access. After that you can sign in as admin.");
    }

    @GetMapping("/me")
    public Map<String, Object> me(@RequestHeader(value = "Authorization", required = false) String h) {
        return session(auth.user(h));
    }

    /** Logging out gives the account a new token, so the old one stops working everywhere. */
    @PostMapping("/logout")
    public void logout(@RequestHeader(value = "Authorization", required = false) String h) {
        AppUser u = auth.user(h);
        Auth.issue(u);
        users.save(u);
    }

    /** Always gives the same answer, so nobody can use it to find out which emails are registered. */
    @PostMapping("/forgot")
    public Map<String, String> forgot(@RequestBody Forgot r, HttpServletRequest req) {
        limit("forgot:" + req.getRemoteAddr(), 5, 3_600_000L); // 5 requests per hour per address
        String key = "forgotmail:" + clean(r.email());
        if (!limiter.blocked(key, 3, 3_600_000L)) { // at most 3 emails per hour for one account
            limiter.hit(key);
            AppUser fu = find(r.email()); // email or mobile number; the link always goes to the registered email
            if (fu != null) sendReset(fu);
        }
        return Map.of("message", "If this email is registered, a password reset link has been sent. The link is valid for 1 hour.");
    }

    @PostMapping("/reset")
    @Transactional
    public Map<String, String> reset(@RequestBody Reset r, HttpServletRequest req) {
        limit("reset:" + req.getRemoteAddr(), 10, 3_600_000L);
        if (r.password() == null || r.password().length() < 6) bad("Password must be at least 6 characters");
        PasswordReset pr = resets.findByTokenHash(sha(r.token() == null ? "" : r.token()))
            .filter(x -> !x.used && x.expiresAt.isAfter(Instant.now()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "This reset link is invalid or has expired. Please request a new one."));
        AppUser u = users.findById(pr.userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "This reset link is invalid or has expired. Please request a new one."));
        u.passwordHash = ENC.encode(r.password());
        Auth.issue(u); // logs the account out on every device
        pr.used = true;
        users.save(u);
        resets.save(pr);
        return Map.of("message", "Password updated. Please log in with your new password.");
    }

    private void sendReset(AppUser u) {
        String raw = Auth.newToken();
        PasswordReset pr = new PasswordReset();
        pr.userId = u.id;
        pr.tokenHash = sha(raw);
        pr.expiresAt = Instant.now().plus(1, ChronoUnit.HOURS);
        resets.save(pr);
        String link = baseUrl + "/reset.html?token=" + raw;
        if (!mailer.configured()) {
            System.out.println("PASSWORD RESET LINK for " + u.email + " (email is not configured, so it is shown here): " + link);
            return;
        }
        mailer.send(u.email, "Reset your ZuzuKidsClub password", "Hi " + u.name + ",\n\nUse this link to choose a new password (valid for 1 hour):\n" + link
            + "\n\nIf you did not ask for this, you can ignore this email.\n\nZuzuKidsClub");
    }

    private static String sha(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> session(AppUser u) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", u.name);
        user.put("email", u.email);
        user.put("phone", u.phone == null ? "" : u.phone);
        user.put("phoneVerified", u.phoneVerified);
        user.put("role", u.role);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("token", u.token);
        res.put("user", user);
        return res;
    }

    private void limit(String key, int max, long windowMs) {
        if (limiter.blocked(key, max, windowMs)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.");
        }
        limiter.hit(key);
    }

    /** Returns the 10-digit mobile number, or null if the text is not a valid Indian mobile number. */
    private static String phone10(String s) {
        if (s == null) return null;
        String d = s.replaceAll("[\\s\\-()]", "");
        if (d.startsWith("+91")) d = d.substring(3);
        else if (d.length() == 12 && d.startsWith("91")) d = d.substring(2);
        else if (d.length() == 11 && d.startsWith("0")) d = d.substring(1);
        return d.matches("[6-9]\\d{9}") ? d : null;
    }

    /** Finds a user by email address or by mobile number. */
    private AppUser find(String idf) {
        if (idf == null || idf.isBlank()) return null;
        String p = phone10(idf.trim());
        if (p != null) return users.findFirstByPhone(p).orElse(null);
        return users.findByEmail(clean(idf)).orElse(null);
    }

    private static String clean(String s) { return s == null ? "" : s.trim().toLowerCase(); }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
