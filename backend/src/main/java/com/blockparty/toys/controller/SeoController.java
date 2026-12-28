package com.blockparty.toys.controller;

import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.seo.SeoHtml;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * /robots.txt                  - tells Google what to skip (admin, api, bag...) and where the sitemap is
 * /feeds/google-merchant.xml   - product feed for Google Merchant Center (free Google Shopping listings)
 * (/sitemap.xml itself is built in AdminExtrasController.)
 * Set APP_BASE_URL to your real address, e.g. https://www.zuzukidsclub.com
 */
@RestController
public class SeoController {

    private final ToyRepository toys;
    private final String base;

    public SeoController(ToyRepository toys, @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.toys = toys;
        this.base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public String robots() {
        return "User-agent: *\nAllow: /\nDisallow: /admin\nDisallow: /admin-login\nDisallow: /api/\nDisallow: /bag\nDisallow: /orders\nDisallow: /login\n"
             + "Sitemap: " + base + "/sitemap.xml\n";
    }

    /** Add this address in Google Merchant Center > Products > Feeds (scheduled fetch). Prices are the normal selling prices. */
    @GetMapping(value = "/feeds/google-merchant.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String merchantFeed() {
        StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            .append("<rss version=\"2.0\" xmlns:g=\"http://base.google.com/ns/1.0\"><channel>\n")
            .append("<title>ZuzuKidsClub</title><link>").append(SeoHtml.esc(base)).append("/</link><description>Toys for kids</description>\n");
        for (Toy t : toys.findByActiveTrueOrderByIdAsc()) {
            if (t.price <= 0 || t.name == null || t.images == null || t.images.isEmpty()) continue; // Google needs a price and a photo
            String desc = t.description != null && !t.description.isBlank() ? SeoHtml.clip(t.description, 4000) : t.name;
            boolean sale = t.mrp > t.price;
            x.append("<item>")
             .append("<g:id>").append(t.id).append("</g:id>")
             .append("<title>").append(SeoHtml.esc(SeoHtml.clip(t.name, 150))).append("</title>")
             .append("<description>").append(SeoHtml.esc(desc)).append("</description>")
             .append("<link>").append(SeoHtml.esc(base + "/toy/" + t.id)).append("</link>")
             .append("<g:image_link>").append(SeoHtml.esc(abs(t.images.get(0)))).append("</g:image_link>");
            for (int i = 1; i < Math.min(t.images.size(), 6); i++)
                x.append("<g:additional_image_link>").append(SeoHtml.esc(abs(t.images.get(i)))).append("</g:additional_image_link>");
            x.append("<g:availability>").append(t.stock > 0 ? "in_stock" : "out_of_stock").append("</g:availability>")
             .append("<g:price>").append(sale ? t.mrp : t.price).append(".00 INR</g:price>");
            if (sale) x.append("<g:sale_price>").append(t.price).append(".00 INR</g:sale_price>");
            x.append("<g:condition>new</g:condition>")
             .append("<g:brand>ZuzuKidsClub</g:brand>")
             .append("<g:identifier_exists>no</g:identifier_exists>")
             .append("<g:google_product_category>1239</g:google_product_category>") // Toys & Games
             ; // age group only when the toy has a real minimum age (0 means "all ages")
            if (t.min >= 3) x.append("<g:age_group>kids</g:age_group>");
            else if (t.min >= 1) x.append("<g:age_group>toddler</g:age_group>");
            if (t.category != null && !t.category.isBlank()) x.append("<g:product_type>").append(SeoHtml.esc(t.category)).append("</g:product_type>");
            x.append("</item>\n");
        }
        return x.append("</channel></rss>\n").toString();
    }

    private String abs(String url) {
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        return base + (url.startsWith("/") ? "" : "/") + url.replace(" ", "%20");
    }
}
