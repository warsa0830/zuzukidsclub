package com.blockparty.toys.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * The one place that sends email. It uses, in this order:
 * 1. Twilio SendGrid (when SENDGRID_API_KEY and SENDGRID_FROM_EMAIL are set), or
 * 2. normal SMTP such as Gmail (when spring.mail.host is set).
 * With neither, {@link #configured()} is false and callers print the text in the console instead.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final ObjectProvider<JavaMailSender> smtp;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String sendGridKey, sendGridFrom, sendGridName, smtpFrom;

    public MailService(ObjectProvider<JavaMailSender> smtp,
                       @Value("${sendgrid.api-key:}") String sendGridKey,
                       @Value("${sendgrid.from-email:}") String sendGridFrom,
                       @Value("${sendgrid.from-name:ZuzuKidsClub}") String sendGridName,
                       @Value("${app.mail-from:warsa0830@gmail.com}") String smtpFrom) {
        this.smtp = smtp;
        this.sendGridKey = sendGridKey == null ? "" : sendGridKey.trim();
        this.sendGridFrom = sendGridFrom == null ? "" : sendGridFrom.trim();
        this.sendGridName = sendGridName;
        this.smtpFrom = smtpFrom;
    }

    private boolean sendGridReady() { return !sendGridKey.isEmpty() && !sendGridFrom.isEmpty(); }

    /** "sendgrid", "smtp" or "none". */
    public String provider() { return sendGridReady() ? "sendgrid" : smtp.getIfAvailable() != null ? "smtp" : "none"; }

    public boolean configured() { return !"none".equals(provider()); }

    /** Sends a plain-text email. Returns true when the provider accepted it; a failure is logged (with the reason) and never thrown. */
    public boolean send(String to, String subject, String text) {
        if (to == null || to.isBlank()) return false;
        try {
            if (sendGridReady()) return viaSendGrid(to.trim(), subject, text);
            JavaMailSender sender = smtp.getIfAvailable();
            if (sender == null) return false;
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(smtpFrom);
            m.setTo(to.trim());
            m.setSubject(subject);
            m.setText(text);
            sender.send(m);
            return true;
        } catch (Exception e) {
            log.warn("Email to {} failed: {}", to, e.getMessage());
            return false;
        }
    }

    private boolean viaSendGrid(String to, String subject, String text) throws Exception {
        Map<String, Object> body = Map.of(
            "personalizations", List.of(Map.of("to", List.of(Map.of("email", to)))),
            "from", Map.of("email", sendGridFrom, "name", sendGridName),
            "subject", subject,
            "content", List.of(Map.of("type", "text/plain", "value", text)));
        HttpRequest rq = HttpRequest.newBuilder(URI.create("https://api.sendgrid.com/v3/mail/send"))
            .timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + sendGridKey)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build();
        HttpResponse<String> rs = http.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (rs.statusCode() / 100 == 2) return true; // SendGrid answers 202 Accepted
        log.warn("SendGrid email to {} failed ({}): {}", to, rs.statusCode(), rs.body());
        return false;
    }
}
