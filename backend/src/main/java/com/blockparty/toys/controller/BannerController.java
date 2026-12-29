package com.blockparty.toys.controller;

import com.blockparty.toys.model.Banner;
import com.blockparty.toys.repository.BannerRepository;
import com.blockparty.toys.security.Auth;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/** Home page banners. Anyone can read the active ones, only admins can change them. */
@RestController
public class BannerController {

    private final BannerRepository repo;
    private final Auth auth;

    public BannerController(BannerRepository repo, Auth auth) {
        this.repo = repo;
        this.auth = auth;
    }

    @GetMapping("/api/banners")
    public List<Banner> active() {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        return repo.findByActiveTrueOrderByPositionAscIdAsc().stream().filter(b -> {
            try {
                if (b.startDate != null && !b.startDate.isBlank() && today.isBefore(java.time.LocalDate.parse(b.startDate))) return false;
                if (b.endDate != null && !b.endDate.isBlank() && today.isAfter(java.time.LocalDate.parse(b.endDate))) return false;
            } catch (java.time.format.DateTimeParseException e) { /* a bad date never hides the banner */ }
            return true;
        }).toList();
    }

    @GetMapping("/api/admin/banners")
    public List<Banner> all(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return repo.findAllByOrderByPositionAscIdAsc();
    }

    @PostMapping("/api/admin/banners")
    @Transactional
    public Banner create(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Banner in) {
        auth.admin(h);
        Banner b = new Banner();
        apply(b, in);
        b.position = repo.findAllByOrderByPositionAscIdAsc().size();
        return repo.save(b);
    }

    @PutMapping("/api/admin/banners/{id}")
    @Transactional
    public Banner update(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody Banner in) {
        auth.admin(h);
        Banner b = find(id);
        apply(b, in);
        return b;
    }

    @PutMapping("/api/admin/banners/{id}/active")
    @Transactional
    public Banner setActive(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id,
                            @RequestBody Map<String, Boolean> body) {
        auth.admin(h);
        Banner b = find(id);
        b.active = Boolean.TRUE.equals(body.get("active"));
        return b;
    }

    /** Moves a banner one place earlier (dir = -1) or later (dir = 1) in the slide order. */
    @PutMapping("/api/admin/banners/{id}/move")
    @Transactional
    public List<Banner> move(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id,
                             @RequestBody Map<String, Integer> body) {
        auth.admin(h);
        List<Banner> list = repo.findAllByOrderByPositionAscIdAsc();
        for (int i = 0; i < list.size(); i++) list.get(i).position = i;
        int from = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id.equals(id)) from = i;
        int dir = body.getOrDefault("dir", 0);
        int to = from + (dir < 0 ? -1 : 1);
        if (from >= 0 && to >= 0 && to < list.size()) {
            list.get(from).position = to;
            list.get(to).position = from;
        }
        return repo.findAllByOrderByPositionAscIdAsc();
    }

    @DeleteMapping("/api/admin/banners/{id}")
    public void delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        repo.deleteById(id);
    }

    private Banner find(Long id) {
        return repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Banner not found"));
    }

    private void apply(Banner b, Banner in) {
        if (in.title == null || in.title.trim().length() < 2 || in.title.trim().length() > 80) bad("The title must be 2 to 80 characters");
        b.title = in.title.trim();
        b.subtitle = in.subtitle == null ? "" : cut(in.subtitle, 120);
        b.buttonText = in.buttonText == null || in.buttonText.isBlank() ? "Shop now" : cut(in.buttonText, 30);
        String link = in.linkUrl == null ? "" : in.linkUrl.trim();
        if (!link.isEmpty() && !(link.startsWith("https://") || (link.matches("[A-Za-z0-9_./?=&%#~-]+") && !link.startsWith("//")))) {
            bad("The link must be a page of this shop (for example shop.html) or start with https://");
        }
        b.linkUrl = link;
        b.placement = in.placement == null || in.placement.isBlank() ? null : cut(in.placement, 60);
        b.mediaType = "VIDEO".equals(in.mediaType) ? "VIDEO" : "IMAGE";
        String url = in.mediaUrl == null ? "" : in.mediaUrl.trim();
        if (!(url.startsWith("/uploads/") || url.startsWith("/banners/") || url.startsWith("https://"))) bad("Upload a photo or video, or paste a link that starts with https://");
        b.mediaUrl = url;
        b.layout = "VIDEO".equals(b.mediaType) || "FULL".equals(in.layout) ? "FULL" : "SPLIT";
        b.active = in.active;
        String mob = in.mobileUrl == null ? "" : in.mobileUrl.trim();
        if (!mob.isEmpty() && !(mob.startsWith("/uploads/") || mob.startsWith("/banners/") || mob.startsWith("https://"))) bad("The phone photo must be an uploaded photo or a link that starts with https://");
        b.mobileUrl = mob.isEmpty() ? null : mob;
        b.startDate = date(in.startDate);
        b.endDate = date(in.endDate);
        if (b.startDate != null && b.endDate != null && b.endDate.compareTo(b.startDate) < 0) bad("The end date must be on or after the start date");
    }

    private static String date(String s) {
        if (s == null || s.isBlank()) return null;
        try { return java.time.LocalDate.parse(s.trim()).toString(); }
        catch (java.time.format.DateTimeParseException e) { bad("Dates must look like 2026-12-31"); return null; }
    }

    private static String cut(String s, int n) {
        s = s.trim();
        return s.length() > n ? s.substring(0, n) : s;
    }

    private static void bad(String m) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }
}
