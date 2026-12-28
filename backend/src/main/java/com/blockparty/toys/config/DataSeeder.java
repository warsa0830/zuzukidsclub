package com.blockparty.toys.config;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Banner;
import com.blockparty.toys.model.Category;
import com.blockparty.toys.model.Coupon;
import com.blockparty.toys.model.Setting;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.BannerRepository;
import com.blockparty.toys.repository.CategoryRepository;
import com.blockparty.toys.repository.CouponRepository;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.repository.UserRepository;
import com.blockparty.toys.security.Auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** On first start: creates the shop menu, loads the sample toys and creates the admin account. */
@Component
@org.springframework.core.annotation.Order(1) // runs before CatalogImporter
public class DataSeeder implements CommandLineRunner {

    private static final Map<String, List<String>> TREE = new LinkedHashMap<>();
    private static final Map<String, String[]> BY_NAME = new LinkedHashMap<>();
    private static final Map<String, String[]> OLD = new LinkedHashMap<>();
    static {
        TREE.put("Action Toys & Vehicles", List.of("Action Figures", "Vehicles & Tracksets", "Blasters & Accessories"));
        TREE.put("Art & Craft", List.of("Activity Kits", "STEAM"));
        TREE.put("Construction & Building", List.of("Building", "Construction"));
        TREE.put("Dolls & Roleplay", List.of("Dolls & Playsets", "Roleplay"));
        TREE.put("Games & Puzzles", List.of("Board & Card Games", "Puzzles"));
        TREE.put("Infant & Preschool", List.of("Baby Toys", "Baby Gear & Utility", "Baby Personal Care"));
        TREE.put("Lifestyle", List.of("Music", "Bubble Play", "Novelty Toys"));
        TREE.put("Soft Toys", List.of("Stuffed Animals & Figures", "Pillows & Accessories"));
        TREE.put("Sports & Outdoor", List.of("Blasters & Accessories", "Outdoor Sports", "Indoor Sports"));
        TREE.put("Ride-Ons & Cycles", List.of("Ride-Ons", "Scooters", "Cycles & Tricycles"));
        BY_NAME.put("Soft stacking cups", new String[]{"Infant & Preschool", "Baby Toys"});
        BY_NAME.put("Cuddly animal friends", new String[]{"Soft Toys", "Stuffed Animals & Figures"});
        BY_NAME.put("Baby sensory play toy", new String[]{"Infant & Preschool", "Baby Toys"});
        BY_NAME.put("Classic wooden blocks", new String[]{"Construction & Building", "Building"});
        BY_NAME.put("Giant building blocks", new String[]{"Construction & Building", "Building"});
        BY_NAME.put("Toy truck adventure set", new String[]{"Action Toys & Vehicles", "Vehicles & Tracksets"});
        BY_NAME.put("Little doctor play set", new String[]{"Dolls & Roleplay", "Roleplay"});
        BY_NAME.put("Mini chef kitchen set", new String[]{"Dolls & Roleplay", "Roleplay"});
        BY_NAME.put("Tea party play set", new String[]{"Dolls & Roleplay", "Roleplay"});
        BY_NAME.put("Colorful bead learning toy", new String[]{"Games & Puzzles", "Puzzles"});
        BY_NAME.put("Brick builders creative set", new String[]{"Construction & Building", "Construction"});
        BY_NAME.put("Tabletop catapult challenge", new String[]{"Sports & Outdoor", "Indoor Sports"});
        OLD.put("Baby Toys", new String[]{"Infant & Preschool", "Baby Toys"});
        OLD.put("Building Blocks", new String[]{"Construction & Building", "Building"});
        OLD.put("Vehicles", new String[]{"Action Toys & Vehicles", "Vehicles & Tracksets"});
        OLD.put("Pretend Play", new String[]{"Dolls & Roleplay", "Roleplay"});
        OLD.put("Games & Puzzles", new String[]{"Games & Puzzles", "Puzzles"});
    }

    private final ToyRepository toys;
    private final UserRepository users;
    private final CategoryRepository categories;
    private final BannerRepository banners;
    private final CouponRepository coupons;
    private final SettingRepository settingsRepo;
    private final ObjectMapper mapper;

    @Value("${app.admin-email}") private String adminEmail;
    @Value("${app.admin-password}") private String adminPassword;
    @Value("${app.production:false}") private boolean production;

    public DataSeeder(ToyRepository toys, UserRepository users, CategoryRepository categories, BannerRepository banners, CouponRepository coupons, SettingRepository settingsRepo, ObjectMapper mapper) {
        this.coupons = coupons;
        this.settingsRepo = settingsRepo;
        this.toys = toys;
        this.users = users;
        this.categories = categories;
        this.banners = banners;
        this.mapper = mapper;
    }

    @Override
    public void run(String... args) throws Exception {
        if (!settingsRepo.existsById("coupon.seeded")) { // once only: a starter coupon, the admin can edit, turn off or delete it
            if (coupons.count() == 0) {
                Coupon c = new Coupon();
                c.code = "WELCOME100";
                c.description = "₹100 off your first order";
                c.type = "FLAT";
                c.value = 100;
                c.minOrder = 499;
                c.newCustomersOnly = true;
                coupons.save(c);
            }
            settingsRepo.save(new Setting("coupon.seeded", "1"));
        }
        if (categories.count() == 0) {
            int pos = 0;
            for (Map.Entry<String, List<String>> e : TREE.entrySet()) {
                Category m = new Category();
                m.name = e.getKey();
                m.position = pos++;
                m = categories.save(m);
                for (String s : e.getValue()) {
                    Category c = new Category();
                    c.name = s;
                    c.parentId = m.id;
                    c.position = pos++;
                    categories.save(c);
                }
            }
        }
        if (toys.count() == 0) {
            try (InputStream in = new ClassPathResource("seed-toys.json").getInputStream()) {
                toys.saveAll(Arrays.asList(mapper.readValue(in, Toy[].class)));
            }
        }
        // Older databases: move toys from the first simple categories into the new menu.
        for (Toy t : toys.findAll()) {
            String[] move = BY_NAME.get(t.name);
            if (move == null) move = OLD.get(t.category);
            if (t.subCategory == null && OLD.containsKey(t.category) && move != null) {
                t.category = move[0];
                t.subCategory = move[1];
                toys.save(t);
            }
        }
        boolean hasAdmin = users.findAll().stream().anyMatch(u -> "ADMIN".equals(u.role));
        if (production) { // live server: never run with the well-known default admin password
            for (AppUser u : users.findAll())
                if ("ADMIN".equals(u.role) && u.passwordHash != null && new BCryptPasswordEncoder().matches("Admin@123", u.passwordHash))
                    throw new IllegalStateException("APP_PRODUCTION is on but an admin still has the default password. Change it first.");
            if (!hasAdmin && adminPassword.length() < 10)
                throw new IllegalStateException("APP_PRODUCTION is on: set ADMIN_PASSWORD to at least 10 characters.");
        }
        if (!hasAdmin) {
            AppUser a = new AppUser();
            a.name = "Admin";
            a.email = adminEmail.trim().toLowerCase();
            a.passwordHash = new BCryptPasswordEncoder().encode(adminPassword);
            a.role = "ADMIN";
            a.token = Auth.newToken();
            users.save(a);
            System.out.println("Admin account created: " + a.email + "  (change the password with ADMIN_PASSWORD before going live)");
        }
    }
}
