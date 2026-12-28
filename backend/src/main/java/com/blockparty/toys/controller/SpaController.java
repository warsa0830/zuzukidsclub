package com.blockparty.toys.controller;

import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.ReviewRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.service.OfferService;
import com.blockparty.toys.seo.SeoHtml;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The shop is a React single-page app: its pages (/shop, /toy/5, /bag ...) are not files, so every one of them is
 * answered with index.html and React shows the right page.
 * Before sending it, this controller writes the page's own title, description, link preview and Google product data
 * into the html, so Google, WhatsApp and Facebook can read it without running JavaScript.
 */
@Controller
public class SpaController {

    private static final String BRAND = "ZuzuKidsClub";

    private static final Map<String, String[]> PUBLIC = Map.ofEntries(
        Map.entry("/shop", new String[]{"Shop toys by age and category – " + BRAND, "Browse toys for every age and budget: RC cars, robots, kitchen sets, water toys and more. Safe, fun toys with delivery across India."}),
        Map.entry("/offers", new String[]{"Toy offers and discounts – " + BRAND, "Today's offers and discounts on kids' toys. Limited-time deals with delivery across India."}),
        Map.entry("/about", new String[]{"About us – " + BRAND, BRAND + " is a toy shop in Pune, Maharashtra selling safe, fun toys for kids of every age, delivered across India."}),
        Map.entry("/contact", new String[]{"Contact us – " + BRAND, "Questions about a toy or an order? Contact the " + BRAND + " team."}),
        Map.entry("/bulk-enquiry", new String[]{"Bulk and gift orders – " + BRAND, "Buying toys in bulk for a birthday, school, event or return gifts? Send us an enquiry for the best price."}),
        Map.entry("/shipping-policy", new String[]{"Shipping and delivery – " + BRAND, "How we ship toys across India, delivery times and charges."}),
        Map.entry("/returns-refunds", new String[]{"Returns and refunds – " + BRAND, "Our returns, refund and replacement policy for toys."}),
        Map.entry("/cancellation-policy", new String[]{"Order cancellation policy – " + BRAND, "How to cancel an order and when you get your money back."}),
        Map.entry("/cancellation-return", new String[]{"Cancellation and returns – " + BRAND, "Cancellation, return and refund information."}),
        Map.entry("/privacy-policy", new String[]{"Privacy policy – " + BRAND, "How " + BRAND + " collects, uses and protects your personal information."}),
        Map.entry("/terms", new String[]{"Terms and conditions – " + BRAND, "The terms for using the " + BRAND + " website and buying our products."})
    );

    private final ToyRepository toys;
    private final ReviewRepository reviews;
    private final OfferService offers;
    private final String base;
    private final String shopAddress;
    private final String shopPhone;
    private String template; // index.html, read once

    public SpaController(ToyRepository toys, ReviewRepository reviews, OfferService offers,
                         @Value("${app.base-url:http://localhost:8080}") String baseUrl,
                         @Value("${shop.address:}") String shopAddress,
                         @Value("${shop.phone:}") String shopPhone) {
        this.toys = toys;
        this.reviews = reviews;
        this.offers = offers;
        this.base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.shopAddress = shopAddress;
        this.shopPhone = shopPhone;
    }

    // ---------- home ----------
    @GetMapping("/")
    public ResponseEntity<String> home() {
        SeoHtml.Page p = new SeoHtml.Page();
        p.title = BRAND + " – Toys for every age";
        p.description = "Safe, fun toys for kids of every age. Shop RC cars, robots, kitchen sets and more by age and category, with offers and delivery across India.";
        p.canonical = base + "/";
        p.image = base + "/zuzukidsclub-logo.png";
        p.jsonLd = "[" + organizationJson() + "," + websiteJson() + "]";
        p.noscript = "<h1>" + BRAND + " – toys for kids</h1><p>" + SeoHtml.esc(p.description) + "</p><p><a href=\"/shop\">Shop all toys</a></p>";
        return page(p, HttpStatus.OK);
    }

    // ---------- shop (all toys, or one category) ----------
    @GetMapping("/shop")
    public ResponseEntity<String> shop(@RequestParam(required = false) String cat, @RequestParam(required = false) String q) {
        String[] d = PUBLIC.get("/shop");
        SeoHtml.Page p = new SeoHtml.Page();
        p.title = d[0];
        p.description = d[1];
        p.canonical = base + "/shop";
        p.image = base + "/zuzukidsclub-logo.png";
        if (cat != null && !cat.isBlank() && cat.length() <= 60) {
            p.title = SeoHtml.clip(cat, 60) + " toys for kids – " + BRAND;
            p.description = "Shop " + SeoHtml.clip(cat, 60) + " toys for kids at " + BRAND + ". Great prices, safe toys and delivery across India.";
            p.canonical = base + "/shop?cat=" + java.net.URLEncoder.encode(cat, StandardCharsets.UTF_8);
        }
        p.noindex = q != null && !q.isBlank(); // search results pages should not be listed
        p.noscript = "<h1>" + SeoHtml.esc(p.title) + "</h1><p>" + SeoHtml.esc(p.description) + "</p>";
        return page(p, HttpStatus.OK);
    }

    // ---------- one toy ----------
    @GetMapping("/toy/{id}")
    public ResponseEntity<String> toy(@PathVariable Long id) {
        Toy t = toys.findById(id).filter(x -> x.active).orElse(null);
        SeoHtml.Page p = new SeoHtml.Page();
        if (t == null) { // gone or hidden: Google should drop it
            p.title = "Toy not found – " + BRAND;
            p.noindex = true;
            return page(p, HttpStatus.NOT_FOUND);
        }
        int price = offers.priceFor(t, offers.live());
        String where = t.min > 0 || t.max < 99 ? " for ages " + t.min + (t.max < 99 ? "-" + t.max : "+") : "";
        p.title = SeoHtml.clip(t.name, 70) + " – Buy online | " + BRAND;
        p.description = t.description != null && t.description.trim().length() > 40
            ? SeoHtml.clip(t.description, 155)
            : "Buy " + t.name + where + " at " + BRAND + " for ₹" + price + ". Safe, fun toys with delivery across India.";
        p.canonical = base + "/toy/" + t.id;
        p.image = t.images != null && !t.images.isEmpty() ? absolute(t.images.get(0)) : base + "/zuzukidsclub-logo.png";
        p.type = "product";
        p.jsonLd = productJson(t, price, p);
        p.noscript = "<h1>" + SeoHtml.esc(t.name) + "</h1><p>" + SeoHtml.esc(p.description) + "</p><p>₹" + price + "</p>";
        return page(p, HttpStatus.OK);
    }

    // ---------- legal / info pages ----------
    @GetMapping({"/about", "/contact", "/bulk-enquiry", "/privacy-policy", "/terms", "/cancellation-return",
                 "/shipping-policy", "/returns-refunds", "/cancellation-policy", "/offers"})
    public ResponseEntity<String> info(jakarta.servlet.http.HttpServletRequest req) {
        String path = req.getRequestURI();
        String[] d = PUBLIC.get(path);
        SeoHtml.Page p = new SeoHtml.Page();
        p.title = d != null ? d[0] : BRAND;
        p.description = d != null ? d[1] : null;
        p.canonical = base + path;
        p.image = base + "/zuzukidsclub-logo.png";
        p.noscript = "<h1>" + SeoHtml.esc(p.title) + "</h1>" + (p.description != null ? "<p>" + SeoHtml.esc(p.description) + "</p>" : "");
        return page(p, HttpStatus.OK);
    }

    // ---------- private pages: never list in Google ----------
    @GetMapping({"/bag", "/login", "/forgot", "/reset", "/orders", "/wishlist", "/admin", "/admin-login"})
    public ResponseEntity<String> privatePage(jakarta.servlet.http.HttpServletRequest req) {
        SeoHtml.Page p = new SeoHtml.Page();
        p.title = BRAND;
        p.noindex = true;
        return page(p, HttpStatus.OK);
    }

    // ---------- helpers ----------

    private ResponseEntity<String> page(SeoHtml.Page p, HttpStatus status) {
        try {
            return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML).body(SeoHtml.inject(template(), p));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.TEXT_PLAIN).body("The shop page is not built yet. Run: npm run deploy (in the frontend folder).");
        }
    }

    private synchronized String template() throws IOException {
        if (template == null) {
            try (var in = new ClassPathResource("static/index.html").getInputStream()) {
                template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return template;
    }

    private String absolute(String url) {
        if (url == null || url.isBlank()) return base + "/zuzukidsclub-logo.png";
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        return base + (url.startsWith("/") ? "" : "/") + url.replace(" ", "%20");
    }

    private String organizationJson() {
        return "{\"@context\":\"https://schema.org\",\"@type\":\"Organization\",\"name\":" + SeoHtml.json(BRAND)
            + ",\"url\":" + SeoHtml.json(base + "/") + ",\"logo\":" + SeoHtml.json(base + "/zuzukidsclub-logo.png")
            + (shopPhone.isBlank() || shopPhone.contains("00000") ? "" : ",\"telephone\":" + SeoHtml.json(shopPhone))
            + (shopAddress.isBlank() ? "" : ",\"address\":{\"@type\":\"PostalAddress\",\"streetAddress\":" + SeoHtml.json(shopAddress) + ",\"addressLocality\":\"Pune\",\"addressRegion\":\"Maharashtra\",\"addressCountry\":\"IN\"}")
            + "}";
    }

    private String websiteJson() {
        return "{\"@context\":\"https://schema.org\",\"@type\":\"WebSite\",\"name\":" + SeoHtml.json(BRAND) + ",\"url\":" + SeoHtml.json(base + "/")
            + ",\"potentialAction\":{\"@type\":\"SearchAction\",\"target\":" + SeoHtml.json(base + "/shop?q={search_term_string}")
            + ",\"query-input\":\"required name=search_term_string\"}}";
    }

    /** Google "Product" data: lets search show price, stock and stars next to the toy. */
    private String productJson(Toy t, int price, SeoHtml.Page p) {
        StringBuilder b = new StringBuilder("{\"@context\":\"https://schema.org\",\"@type\":\"Product\",\"name\":").append(SeoHtml.json(t.name));
        if (t.images != null && !t.images.isEmpty()) {
            b.append(",\"image\":[");
            for (int i = 0; i < Math.min(t.images.size(), 6); i++) b.append(i > 0 ? "," : "").append(SeoHtml.json(absolute(t.images.get(i))));
            b.append("]");
        }
        b.append(",\"description\":").append(SeoHtml.json(p.description));
        if (t.sku != null && !t.sku.isBlank()) b.append(",\"sku\":").append(SeoHtml.json(t.sku));
        else b.append(",\"sku\":").append(SeoHtml.json("ZK-" + t.id));
        if (t.category != null && !t.category.isBlank()) b.append(",\"category\":").append(SeoHtml.json(t.category));
        b.append(",\"brand\":{\"@type\":\"Brand\",\"name\":").append(SeoHtml.json(BRAND)).append("}");
        b.append(",\"offers\":{\"@type\":\"Offer\",\"url\":").append(SeoHtml.json(base + "/toy/" + t.id))
         .append(",\"priceCurrency\":\"INR\",\"price\":\"").append(price).append("\"")
         .append(",\"itemCondition\":\"https://schema.org/NewCondition\"")
         .append(",\"availability\":\"").append(t.stock > 0 ? "https://schema.org/InStock" : "https://schema.org/OutOfStock").append("\"}");
        for (Object[] row : reviews.stats()) {
            if (((Number) row[0]).longValue() == t.id && ((Number) row[2]).longValue() > 0) {
                double avg = Math.round(((Number) row[1]).doubleValue() * 10) / 10.0;
                b.append(",\"aggregateRating\":{\"@type\":\"AggregateRating\",\"ratingValue\":\"").append(avg)
                 .append("\",\"reviewCount\":\"").append(((Number) row[2]).longValue()).append("\"}");
            }
        }
        return b.append("}").toString();
    }
}
