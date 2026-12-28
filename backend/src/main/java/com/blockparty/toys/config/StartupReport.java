package com.blockparty.toys.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Prints, once the app has started, which integrations are really switched on and what is missing.
 * Only yes/no is shown, never a secret. If your keys "do nothing", this is the first place to look.
 */
@Component
public class StartupReport {

    private final Environment env;

    public StartupReport(Environment env) { this.env = env; }

    private boolean has(String key) { String v = env.getProperty(key, ""); return v != null && !v.isBlank(); }

    private String missing(String... keys) {
        List<String> m = new ArrayList<>();
        for (String k : keys) if (!has(k)) m.add(k);
        return String.join(", ", m);
    }

    private static String line(String name, String value) { return String.format("  %-22s %s%n", name, value); }

    @EventListener(ApplicationReadyEvent.class)
    public void report() {
        StringBuilder b = new StringBuilder("\n======== ZuzuKidsClub: what is switched on ========\n");
        String[] profiles = env.getActiveProfiles();
        b.append(line("Active profile", profiles.length == 0 ? "none" : String.join(",", profiles)));
        File here = new File("application-local.properties"), inBackend = new File("backend/application-local.properties");
        if (here.exists()) b.append(line("Local settings file", "found: " + here.getAbsolutePath()));
        else if (inBackend.exists()) b.append(line("Local settings file", "found: " + inBackend.getAbsolutePath()));
        else b.append(line("Local settings file", "NOT FOUND. Looked in: " + new File(".").getAbsolutePath() + " (it must be named application-local.properties)"));
        for (String wrong : new String[]{"application-local.properties.txt", "application-local.properties.example", "backend/application-local.properties.txt"})
            if (new File(wrong).exists() && !here.exists() && !inBackend.exists()) b.append("  !! Found '" + wrong + "'. Rename it to application-local.properties\n");

        String ship = missing("shiprocket.email", "shiprocket.password", "shipping.pickup-pincode");
        b.append(line("Courier shipping", ship.isEmpty() ? "ON (Shiprocket, pickup pincode " + env.getProperty("shipping.pickup-pincode") + ")" : "OFF, missing: " + ship));

        String otp = missing("twilio.account-sid", "twilio.auth-token", "twilio.verify-service-sid");
        b.append(line("OTP by SMS", otp.isEmpty() ? "ON (Twilio Verify)" : "console only (the code is printed here), missing: " + otp));

        boolean twilio = has("twilio.account-sid") && has("twilio.auth-token");
        b.append(line("Order events", env.getProperty("notify.events", "")));
        boolean sms = Boolean.parseBoolean(env.getProperty("notify.sms", "false"));
        boolean wa = Boolean.parseBoolean(env.getProperty("notify.whatsapp", "false"));
        if (!sms) b.append(line("Order SMS", "OFF (NOTIFY_SMS is not true)"));
        else if (!twilio) b.append(line("Order SMS", "console only, missing: " + missing("twilio.account-sid", "twilio.auth-token")));
        else if (!has("twilio.sms-from") && !has("twilio.messaging-service-sid")) b.append(line("Order SMS", "ON but NO sender: set TWILIO_SMS_FROM (or TWILIO_MESSAGING_SERVICE_SID)"));
        else b.append(line("Order SMS", "ON"));
        if (!wa) b.append(line("Order WhatsApp", "OFF (NOTIFY_WHATSAPP is not true)"));
        else if (!twilio) b.append(line("Order WhatsApp", "console only, missing: " + missing("twilio.account-sid", "twilio.auth-token")));
        else if (!has("twilio.whatsapp-from") && !has("twilio.whatsapp-messaging-service-sid")) b.append(line("Order WhatsApp", "ON but NO sender: set TWILIO_WHATSAPP_FROM"));
        else {
            long templates = Arrays.stream(new String[]{"order-confirmed", "shipped", "out-for-delivery", "delivered"}).filter(t -> has("twilio.wa-template." + t)).count();
            b.append(line("Order WhatsApp", "ON (" + templates + " of 4 templates set" + (templates == 0 ? ": plain text only works in the Twilio sandbox" : "") + ")"));
        }

        if (has("sendgrid.api-key") && has("sendgrid.from-email")) b.append(line("Email", "ON via Twilio SendGrid (from " + env.getProperty("sendgrid.from-email") + ")"));
        else if (has("spring.mail.host")) b.append(line("Email", "ON via SMTP " + env.getProperty("spring.mail.host") + (has("spring.mail.username") ? "" : "  !! spring.mail.username is empty")));
        else b.append(line("Email", "console only. For SendGrid set SENDGRID_API_KEY + SENDGRID_FROM_EMAIL; for Gmail set spring.mail.host"));
        b.append("===================================================");
        System.out.println(b);
    }
}
