package com.blockparty.toys.controller;

import com.blockparty.toys.model.Category;
import com.blockparty.toys.model.Setting;
import com.blockparty.toys.repository.SettingRepository;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.repository.CategoryRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** The shop menu: main categories with their sub-categories. Anyone can read it, only admins can change it. */
@RestController
public class CategoryController {

    public record Req(String name, Long parentId) {}

    private final CategoryRepository categories;
    private final ToyRepository toys;
    private final Auth auth;

    private final SettingRepository settings;

    public CategoryController(SettingRepository settings, CategoryRepository categories, ToyRepository toys, Auth auth) {
        this.settings = settings;
        this.categories = categories;
        this.toys = toys;
        this.auth = auth;
    }

    @GetMapping("/api/categories")
    public List<Map<String, Object>> tree() {
        List<Category> all = categories.findAllByOrderByPositionAscIdAsc();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Category c : all) {
            if (c.parentId != null) continue;
            List<Map<String, Object>> kids = new ArrayList<>();
            for (Category s : all) {
                if (c.id.equals(s.parentId)) kids.add(node(s, null));
            }
            out.add(node(c, kids));
        }
        return out;
    }

    private static Map<String, Object> node(Category c, List<Map<String, Object>> children) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.id);
        m.put("name", c.name);
        m.put("image", c.image);
        if (children != null) m.put("children", children);
        return m;
    }

    @PostMapping("/api/admin/categories")
    @Transactional
    public List<Map<String, Object>> create(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Req r) {
        auth.admin(h);
        String name = clean(r.name());
        if (r.parentId() != null) {
            Category parent = categories.findById(r.parentId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Parent category not found"));
            if (parent.parentId != null) bad("A sub-category cannot have its own sub-categories");
        }
        boolean exists = r.parentId() == null
            ? categories.findByNameIgnoreCaseAndParentIdIsNull(name).isPresent()
            : categories.findByNameIgnoreCaseAndParentId(name, r.parentId()).isPresent();
        if (exists) bad("That category already exists");
        Category c = new Category();
        c.name = name;
        c.parentId = r.parentId();
        c.position = (int) categories.count() + 1;
        categories.save(c);
        return tree();
    }

    /** Renaming also updates the toys that use the name. */
    @PutMapping("/api/admin/categories/{id}")
    @Transactional
    public List<Map<String, Object>> rename(@RequestHeader(value = "Authorization", required = false) String h,
                                            @PathVariable Long id, @RequestBody Map<String, String> body) {
        auth.admin(h);
        String name = clean(body.get("name"));
        Category c = categories.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        boolean clash = c.parentId == null
            ? categories.findByNameIgnoreCaseAndParentIdIsNull(name).filter(x -> !x.id.equals(id)).isPresent()
            : categories.findByNameIgnoreCaseAndParentId(name, c.parentId).filter(x -> !x.id.equals(id)).isPresent();
        if (clash) bad("That category already exists");
        if (c.parentId == null) {
            for (Toy t : toys.findByCategory(c.name)) t.category = name;
        } else {
            Category parent = categories.findById(c.parentId).orElseThrow();
            for (Toy t : toys.findByCategoryAndSubCategory(parent.name, c.name)) t.subCategory = name;
        }
        c.name = name;
        return tree();
    }

    /** Sets or clears (empty text) the card photo of a category. */
    @PutMapping("/api/admin/categories/{id}/image")
    @Transactional
    public List<Map<String, Object>> image(@RequestHeader(value = "Authorization", required = false) String h,
                                           @PathVariable Long id, @RequestBody Map<String, String> body) {
        auth.admin(h);
        Category c = categories.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        String url = Objects.toString(body.get("image"), "").trim();
        if (url.length() > 300 || !(url.isEmpty() || url.startsWith("/uploads/") || url.startsWith("https://"))) bad("Use an uploaded photo or an https:// link");
        c.image = url;
        return tree();
    }

    /** Photo of the "Shop all" card on the home page (empty when none is set). */
    @GetMapping("/api/categories/shop-all-image")
    public Map<String, String> shopAllImage() {
        return Map.of("image", settings.findById("shopAllImage").map(s -> Objects.toString(s.val, "")).orElse(""));
    }

    @PutMapping("/api/admin/categories/shop-all-image")
    public Map<String, String> setShopAllImage(@RequestHeader(value = "Authorization", required = false) String h,
                                               @RequestBody Map<String, String> body) {
        auth.admin(h);
        String url = Objects.toString(body.get("image"), "").trim();
        if (url.length() > 255 || !(url.isEmpty() || url.startsWith("/uploads/") || url.startsWith("https://"))) bad("Use an uploaded photo or an https:// link");
        settings.save(new Setting("shopAllImage", url));
        return Map.of("image", url);
    }

    @DeleteMapping("/api/admin/categories/{id}")
    @Transactional
    public List<Map<String, Object>> delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        Category c = categories.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        if (c.parentId == null) {
            boolean hasKids = categories.findAll().stream().anyMatch(x -> id.equals(x.parentId));
            if (hasKids) bad("Delete its sub-categories first");
            int n = toys.findByCategory(c.name).size();
            if (n > 0) bad(n + " toy(s) use this category. Move them to another category first.");
        } else {
            Category parent = categories.findById(c.parentId).orElseThrow();
            int n = toys.findByCategoryAndSubCategory(parent.name, c.name).size();
            if (n > 0) bad(n + " toy(s) use this sub-category. Move them first.");
        }
        categories.delete(c);
        return tree();
    }

    private static String clean(String s) {
        String n = s == null ? "" : s.trim();
        if (n.length() < 2 || n.length() > 40) bad("The name must be 2 to 40 characters");
        return n;
    }

    private static void bad(String m) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }
}
