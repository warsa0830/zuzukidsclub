package com.blockparty.toys.service;

import com.blockparty.toys.model.Order;
import com.blockparty.toys.repository.OrderRepository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tells the customer about their order by SMS, WhatsApp and email.
 *
 * - SMS and WhatsApp go through Twilio's Messages API (same Account SID and Auth Token as the OTP).
 * - Email goes through the shop's normal mail settings (for example a Gmail account with an app password).
 * - Which events send a message is set by NOTIFY_EVENTS; which channels are on by NOTIFY_SMS, NOTIFY_WHATSAPP, NOTIFY_EMAIL.
 * - Each event is sent once per order (remembered on the order), and a failure here never affects the order itself.
 * - When Twilio keys are missing, the message is printed in the backend console instead, so you can see what would be sent.
 */
@Service
public class NotifyService {

    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);

    private final OrderRepository orders;
    private final MailService mailer;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ExecutorService pool = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "notify"); t.setDaemon(true); return t; });

    private final Environment env;
    private final String sid, token, smsFrom, messagingService, waFrom, waService, shopName;
    private final boolean smsOn, waOn, emailOn;
    private final Set<String> events = new LinkedHashSet<>();

    public NotifyService(OrderRepository orders, MailService mailer, Environment env,
                         @Value("${twilio.account-sid:}") String sid,
                         @Value("${twilio.auth-token:}") String token,
                         @Value("${twilio.sms-from:}") String smsFrom,
                         @Value("${twilio.messaging-service-sid:}") String messagingService,
                         @Value("${twilio.whatsapp-from:}") String waFrom,
                         @Value("${twilio.whatsapp-messaging-service-sid:}") String waService,
                         @Value("${notify.sms:false}") boolean smsOn,
                         @Value("${notify.whatsapp:false}") boolean waOn,
                         @Value("${notify.email:true}") boolean emailOn,
                         @Value("${notify.events:ORDER_CONFIRMED,OUT_FOR_DELIVERY,DELIVERED}") String events,
                         @Value("${shop.name:ZuzuKidsClub}") String shopName) {
        this.orders = orders;
        this.env = env;
        this.waService = waService == null ? "" : waService.trim();
        this.mailer = mailer;
        this.sid = sid == null ? "" : sid.trim();
        this.token = token == null ? "" : token.trim();
        this.smsFrom = smsFrom == null ? "" : smsFrom.trim();
        this.messagingService = messagingService == null ? "" : messagingService.trim();
        this.waFrom = waFrom == null ? "" : waFrom.trim();
        this.smsOn = smsOn;
        this.waOn = waOn;
        this.emailOn = emailOn;
        this.shopName = shopName;
        for (String e : (events == null ? "" : events).split(",")) if (!e.isBlank()) this.events.add(e.trim().toUpperCase());
    }

    private boolean twilioReady() { return !sid.isEmpty() && !token.isEmpty(); }

    /**
     * An order event happened: ORDER_CONFIRMED, SHIPPED, OUT_FOR_DELIVERY or DELIVERED.
     * Sends the message on every channel that is switched on, once per order and event.
     */
    public void order(String orderId, String event) {
        try {
            if (!events.contains(event)) return;
            Order o = orders.findById(orderId).orElse(null);
            if (o == null) return;
            String done = o.notified == null ? "" : o.notified;
            if (Arrays.asList(done.split(",")).contains(event)) return; // already told the customer
            o.notified = done.isEmpty() ? event : done + "," + event;
            orders.save(o);

            String text = text(o, event);
            String phone = digits10(o.phone);
            String email = o.email == null ? "" : o.email.trim();
            String subject = shopName + ": " + subject(event) + " (order " + o.id + ")";
            String body = "Hi " + firstName(o) + ",\n\n" + text.replaceFirst("^[^:]*: ", "") + "\n\n" + shopName;

            if (smsOn && phone != null) pool.submit(() -> sms(phone, text));
            Map<String, String> vars = vars(o, event);
            if (waOn && phone != null) pool.submit(() -> whatsapp(phone, text, event, vars));
            if (emailOn && !"ORDER_CONFIRMED".equals(event) && !email.isEmpty()) // the order confirmation email already exists
                pool.submit(() -> email(email, subject, body));
        } catch (Exception e) {
            log.warn("Could not send the {} message for order {}: {}", event, orderId, e.getMessage());
        }
    }

    // ---------- wording (plain characters, so an SMS stays one short message) ----------

    private String text(Order o, String event) {
        String via = o.courierName == null || o.courierName.isBlank() ? "" : " via " + o.courierName;
        return switch (event) {
            case "ORDER_CONFIRMED" -> shopName + ": Hi " + firstName(o) + ", your order " + o.id + " (Rs " + o.total + ") is confirmed. We will message you when it ships.";
            case "SHIPPED" -> shopName + ": your order " + o.id + " has shipped" + via + "."
                + (o.trackingNo == null ? "" : " Tracking no: " + o.trackingNo + ".")
                + (o.trackUrl == null || o.trackUrl.isBlank() ? "" : " Track: " + o.trackUrl);
            case "OUT_FOR_DELIVERY" -> shopName + ": your order " + o.id + " is out for delivery today" + via + "."
                + ("COD".equals(o.paymentMethod) ? " Please keep Rs " + o.total + " ready." : "");
            case "DELIVERED" -> shopName + ": your order " + o.id + " has been delivered. Thank you for shopping with us!";
            default -> shopName + ": update on your order " + o.id + ".";
        };
    }

    /**
     * The values for the WhatsApp template of this event, in the order of its {{1}}, {{2}} ... placeholders.
     * WhatsApp rejects empty values, so a missing detail gets a short fallback.
     */
    private Map<String, String> vars(Order o, String event) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("1", firstName(o));
        v.put("2", o.id);
        switch (event) {
            case "ORDER_CONFIRMED" -> v.put("3", String.valueOf(o.total));
            case "SHIPPED" -> {
                v.put("3", o.courierName == null || o.courierName.isBlank() ? "our courier partner" : o.courierName);
                v.put("4", o.trackingNo == null || o.trackingNo.isBlank() ? "will be shared soon" : o.trackingNo);
            }
            case "OUT_FOR_DELIVERY" -> v.put("3", "COD".equals(o.paymentMethod) ? "Please keep Rs " + o.total + " ready." : "Your order is already paid.");
            default -> { }
        }
        return v;
    }

    private static String subject(String event) {
        return switch (event) {
            case "ORDER_CONFIRMED" -> "Order confirmed";
            case "SHIPPED" -> "Your order has shipped";
            case "OUT_FOR_DELIVERY" -> "Out for delivery today";
            case "DELIVERED" -> "Delivered";
            default -> "Order update";
        };
    }

    private static String firstName(Order o) {
        String n = o.name == null ? "" : o.name.trim();
        int sp = n.indexOf(' ');
        return n.isEmpty() ? "there" : (sp > 0 ? n.substring(0, sp) : n);
    }

    private static String digits10(String s) {
        String d = s == null ? "" : s.replaceAll("\\D", "");
        if (d.length() > 10) d = d.substring(d.length() - 10);
        return d.matches("[6-9]\\d{9}") ? d : null;
    }

    // ---------- channels ----------

    private void sms(String phone10, String text) {
        String from = smsFrom.isEmpty() ? null : smsFrom;
        if (twilioReady() && from == null && messagingService.isEmpty()) { log.warn("SMS not sent: set TWILIO_SMS_FROM (a Twilio number) or TWILIO_MESSAGING_SERVICE_SID"); return; }
        send("SMS", "+91" + phone10, from, text, null, null);
    }

    private void whatsapp(String phone10, String text, String event, Map<String, String> vars) {
        if (twilioReady() && waFrom.isEmpty() && waService.isEmpty()) { log.warn("WhatsApp not sent: set TWILIO_WHATSAPP_FROM (for example whatsapp:+14155238886 for the sandbox)"); return; }
        String from = waFrom.isEmpty() ? null : (waFrom.startsWith("whatsapp:") ? waFrom : "whatsapp:" + waFrom);
        String tpl = env.getProperty("twilio.wa-template." + event.toLowerCase().replace('_', '-'), "").trim();
        String json = null;
        if (!tpl.isEmpty()) {
            try { json = mapper.writeValueAsString(vars); } catch (Exception e) { tpl = ""; }
        }
        // With an approved template this works at any time; without one it is a plain text message, which WhatsApp only allows
        // inside the sandbox or within 24 hours after the customer last wrote to you.
        send("WhatsApp", "whatsapp:+91" + phone10, from, text, tpl.isEmpty() ? null : tpl, json);
    }

    private void send(String channel, String to, String from, String text, String contentSid, String contentVars) {
        if (!twilioReady()) { System.out.println("NOTIFY " + channel + " to " + to + " (Twilio is not set up, so it is shown here): " + text); return; }
        try {
            StringBuilder f = new StringBuilder("To=").append(enc(to));
            if (contentSid != null) f.append("&ContentSid=").append(enc(contentSid)).append("&ContentVariables=").append(enc(contentVars)); // a template replaces Body
            else f.append("&Body=").append(enc(text));
            boolean viaService = channel.equals("SMS") ? from == null : !waService.isEmpty();
            if (viaService) f.append("&MessagingServiceSid=").append(enc(channel.equals("SMS") ? messagingService : waService));
            else f.append("&From=").append(enc(from));
            HttpRequest rq = HttpRequest.newBuilder(URI.create("https://api.twilio.com/2010-04-01/Accounts/" + sid + "/Messages.json"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString((sid + ":" + token).getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(f.toString())).build();
            HttpResponse<String> rs = http.send(rq, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode j = mapper.readTree(rs.body() == null || rs.body().isBlank() ? "{}" : rs.body());
            String shown = to.length() > 4 ? "***" + to.substring(to.length() - 4) : to;
            if (rs.statusCode() / 100 == 2) log.info("Twilio {} handed over for {} (status {}, SID {}). Delivery is reported later in the Twilio console.", channel, shown, j.path("status").asText(""), j.path("sid").asText(""));
            else log.warn("Twilio {} to {} FAILED (code {}): {}", channel, shown, j.path("code").asText(String.valueOf(rs.statusCode())), j.path("message").asText(""));
        } catch (Exception e) {
            log.warn("Twilio {} to {} failed: {}", channel, to, e.getMessage());
        }
    }

    private void email(String to, String subject, String body) {
        if (!mailer.configured()) { System.out.println("NOTIFY EMAIL to " + to + " (email is not set up, so it is shown here): " + subject + " / " + body); return; }
        if (mailer.send(to, subject, body)) log.info("Email sent to {} via {}", to, mailer.provider());
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
