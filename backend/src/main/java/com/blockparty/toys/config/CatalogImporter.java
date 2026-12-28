package com.blockparty.toys.config;

import com.blockparty.toys.model.Category;
import com.blockparty.toys.model.Setting;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.CategoryRepository;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.repository.ToyRepository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * Adds the toys listed in resources/seed-catalog.json, each one once (a toy you later delete stays deleted).
 * Toys marked "active": false arrive hidden, so you can set the price and stock in Admin > Products and then tick "visible".
 */
@Component
@Order(2)
public class CatalogImporter implements CommandLineRunner {

    /** Sample products for trying out the home page. Off unless app.demo-products=true, so a live shop never gets them by accident. */
    @Value("${app.demo-products:false}")
    private boolean demoProducts;

    private final ToyRepository toys;
    private final CategoryRepository categories;
    private final SettingRepository settings;
    private final ObjectMapper mapper;

    public CatalogImporter(ToyRepository toys, CategoryRepository categories, SettingRepository settings, ObjectMapper mapper) {
        this.toys = toys;
        this.categories = categories;
        this.settings = settings;
        this.mapper = mapper;
    }

    @Override
    public void run(String... args) throws Exception {
        load("seed-catalog.json");
        if (demoProducts) load("seed-demo.json");
    }

    private void load(String file) throws Exception {
        ClassPathResource res = new ClassPathResource(file);
        if (!res.exists()) return;
        JsonNode list;
        try (InputStream in = res.getInputStream()) { list = mapper.readTree(in); }
        for (JsonNode n : list) {
            String sku = n.path("sku").asText("");
            if (sku.isBlank()) continue;
            String flag = "catalog.imported." + sku;
            if (settings.existsById(flag)) {
                if (sku.startsWith("DEMO-")) refreshSamplePhoto(sku, n.path("images").path(0).asText(""));
                continue;
            }
            Toy t = new Toy();
            t.sku = sku;
            t.name = n.path("name").asText();
            t.brand = n.path("brand").asText(null);
            t.category = n.path("category").asText("Action Toys & Vehicles");
            t.subCategory = n.path("subCategory").asText("");
            t.emoji = n.path("emoji").asText("🧸");
            t.color = n.path("color").asText("#ffd6e0");
            t.min = n.path("min").asInt(3);
            t.max = n.path("max").asInt(12);
            t.price = n.path("price").asInt(0);
            t.mrp = n.path("mrp").asInt(t.price);
            t.costPrice = n.path("costPrice").asInt(0);
            t.stock = n.path("stock").asInt(0);
            t.weightGrams = n.path("weightGrams").asInt(0);
            t.trending = n.path("trending").asBoolean(false);
            t.active = n.path("active").asBoolean(true);
            t.description = n.path("description").asText("");
            n.path("features").forEach(f -> t.features.add(f.asText()));
            n.path("images").forEach(f -> t.images.add(f.asText()));
            ensureCategory(t.category, t.subCategory);
            toys.save(t);
            settings.save(new Setting(flag, "1"));
        }
    }

    /** Gives an already loaded sample product its new picture. A photo you uploaded yourself is kept. */
    private void refreshSamplePhoto(String sku, String picture) {
        if (picture.isBlank()) return;
        toys.findAll().stream().filter(t -> sku.equals(t.sku))
            .filter(t -> t.images.stream().allMatch(u -> u.contains("images.pexels.com")))
            .forEach(t -> { t.images.clear(); t.images.add(picture); toys.save(t); });
    }

    private void ensureCategory(String main, String sub) {
        Category m = categories.findByNameIgnoreCaseAndParentIdIsNull(main).orElseGet(() -> {
            Category c = new Category();
            c.name = main;
            c.position = (int) categories.count() + 1;
            return categories.save(c);
        });
        if (sub == null || sub.isBlank()) return;
        if (categories.findByNameIgnoreCaseAndParentId(sub, m.id).isEmpty()) {
            Category c = new Category();
            c.name = sub;
            c.parentId = m.id;
            c.position = (int) categories.count() + 1;
            categories.save(c);
        }
    }
}
