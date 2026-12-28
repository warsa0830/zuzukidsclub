package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Review;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReviewRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.security.RateLimiter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Pattern;

/** Customer reviews with photos and videos. Customers write them (logged in); they show in the shop straight away and the admin can hide or delete them. */
@RestController
public class ReviewController {

    private static final List<String> IMAGES = List.of("jpg", "jpeg", "png", "webp", "gif");
    private static final List<String> VIDEOS = List.of("mp4", "webm", "mov");
    private static final Pattern MEDIA_URL = Pattern.compile("^/uploads/reviews/[0-9a-f\\-]{36}\\.(jpg|jpeg|png|webp|gif|mp4|webm|mov)$");
    private static final List<String> REAL_ORDER = List.of("DELIVERED"); // only a delivered order lets the customer review the toy

    public record NewReview(Integer rating, String comment, List<String> media) {}
    public record StatusBody(String status) {}

    private final ReviewRepository reviews;
    private final ToyRepository toys;
    private final OrderRepository orders;
    private final Auth auth;
    private final RateLimiter limiter;
    private final String uploadDir;

    public ReviewController(ReviewRepository reviews, ToyRepository toys, OrderRepository orders, Auth auth, RateLimiter limiter,
                            @Value("${app.upload-dir:uploads}") String uploadDir) {
        this.reviews = reviews;
        this.toys = toys;
        this.orders = orders;
        this.auth = auth;
        this.limiter = limiter;
        this.uploadDir = uploadDir;
    }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static String ext(String name) { String e = StringUtils.getFilenameExtension(name); return e == null ? "" : e.toLowerCase(); }
    private static boolean isVideo(String url) { return VIDEOS.contains(ext(url)); }

    /** "Priya Sharma" is shown as "Priya S." */
    private static String shortName(String n) {
        if (n == null || n.isBlank()) return "Customer";
        String[] p = n.trim().split("\\s+");
        return p.length > 1 ? p[0] + " " + Character.toUpperCase(p[p.length - 1].charAt(0)) + "." : p[0];
    }

    private Path reviewDir() throws IOException {
        Path d = Paths.get(uploadDir).toAbsolutePath().resolve("reviews");
        Files.createDirectories(d);
        return d;
    }

    // ---------- shoppers ----------

    /** Approved reviews of one toy, plus the average and how many reviews gave 1 to 5 stars. */
    @GetMapping("/api/toys/{id}/reviews")
    public Map<String, Object> list(@PathVariable Long id) {
        List<Review> rs = reviews.findByToyIdAndStatusOrderByCreatedAtDesc(id, "APPROVED");
        int[] hist = new int[5];
        double sum = 0;
        List<Map<String, Object>> out = new ArrayList<>();
        for (Review r : rs) {
            hist[Math.max(1, Math.min(5, r.rating)) - 1]++;
            sum += r.rating;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id);
            m.put("name", shortName(r.userName));
            m.put("rating", r.rating);
            m.put("comment", r.comment);
            m.put("verified", r.verified);
            m.put("createdAt", r.createdAt.toString());
            List<Map<String, String>> media = new ArrayList<>();
            for (String u : r.media) media.add(Map.of("url", u, "type", isVideo(u) ? "video" : "image"));
            m.put("media", media);
            out.add(m);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("count", rs.size());
        res.put("average", rs.isEmpty() ? 0 : Math.round(sum / rs.size() * 10) / 10.0);
        res.put("histogram", hist);
        res.put("reviews", out);
        return res;
    }

    /** Uploads one photo or video for a review. The file is attached when the review is sent. */
    @PostMapping("/api/reviews/upload")
    public Map<String, String> upload(@RequestHeader(value = "Authorization", required = false) String h,
                                      @RequestParam("file") MultipartFile f) throws IOException {
        AppUser u = auth.user(h);
        if (limiter.blocked("revup:" + u.id, 30, 3_600_000L)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many uploads. Please try again later.");
        String ext = ext(f.getOriginalFilename());
        String type = f.getContentType() == null ? "" : f.getContentType();
        boolean video = VIDEOS.contains(ext) && type.startsWith("video/");
        boolean image = IMAGES.contains(ext) && type.startsWith("image/");
        if (!video && !image) bad("Upload a JPG, PNG, WEBP or GIF photo, or an MP4, WEBM or MOV video");
        if (image && f.getSize() > 5_000_000) bad("Photos must be under 5 MB");
        if (video && f.getSize() > 30_000_000) bad("Videos must be under 30 MB");
        limiter.hit("revup:" + u.id);
        String name = UUID.randomUUID() + "." + ext;
        f.transferTo(reviewDir().resolve(name));
        return Map.of("url", "/uploads/reviews/" + name, "type", video ? "video" : "image");
    }

    @PostMapping("/api/toys/{id}/reviews")
    @Transactional
    public Map<String, Object> create(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id,
                                      @RequestBody NewReview in) throws IOException {
        AppUser u = auth.user(h);
        if (toys.findById(id).filter(t -> t.active).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Toy not found");
        if (in.rating() == null || in.rating() < 1 || in.rating() > 5) bad("Please choose 1 to 5 stars");
        String comment = in.comment() == null ? "" : in.comment().replaceAll("[\\p{Cntrl}&&[^\\n]]", "").trim();
        if (comment.length() < 3) bad("Please write a short comment about the toy");
        if (comment.length() > 1500) bad("Please keep the comment under 1500 characters");
        List<String> media = in.media() == null ? List.of() : in.media();
        if (media.size() > 4) bad("You can add up to 4 photos or videos");
        Path dir = reviewDir();
        for (String url : media) {
            if (url == null || !MEDIA_URL.matcher(url).matches() || !Files.exists(dir.resolve(url.substring("/uploads/reviews/".length())))) bad("A photo or video could not be found. Please upload it again.");
        }
        if (!boughtBy(u, id)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only customers who bought this toy and received it can write a review");
        if (reviews.existsByToyIdAndUserId(id, u.id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already reviewed this toy");
        if (limiter.blocked("rev:" + u.id, 5, 3_600_000L)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many reviews. Please try again later.");
        limiter.hit("rev:" + u.id);

        Review r = new Review();
        r.toyId = id;
        r.userId = u.id;
        r.userName = u.name;
        r.rating = in.rating();
        r.comment = comment;
        r.media = new ArrayList<>(media);
        r.verified = boughtBy(u, id);
        reviews.save(r);
        return Map.of("ok", true, "message", "Thank you! Your review is now showing.");
    }

    /** Tells the product page whether to show the review form: logged in, has received this toy, has not reviewed it yet. */
    @GetMapping("/api/toys/{id}/reviews/eligibility")
    public Map<String, Object> eligibility(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        AppUser u;
        try { u = auth.user(h); } catch (RuntimeException e) { return Map.of("canReview", false, "reason", "LOGIN"); }
        if (reviews.existsByToyIdAndUserId(id, u.id)) return Map.of("canReview", false, "reason", "DONE");
        if (!boughtBy(u, id)) return Map.of("canReview", false, "reason", "NOT_BOUGHT");
        return Map.of("canReview", true, "reason", "OK");
    }

    private boolean boughtBy(AppUser u, Long toyId) {
        for (Order o : orders.findByUserIdOrderByCreatedAtDesc(u.id)) {
            if (!REAL_ORDER.contains(o.status)) continue;
            for (Order.Line l : o.items) if (toyId.equals(l.toyId)) return true;
        }
        return false;
    }

    // ---------- admin ----------

    @GetMapping("/api/admin/reviews")
    public List<Map<String, Object>> all(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        Map<Long, String> names = new HashMap<>();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Review r : reviews.findAllByOrderByCreatedAtDesc()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id);
            m.put("toyId", r.toyId);
            m.put("toyName", names.computeIfAbsent(r.toyId, k -> toys.findById(k).map(t -> t.name).orElse("(deleted toy)")));
            m.put("userName", r.userName);
            m.put("rating", r.rating);
            m.put("comment", r.comment);
            m.put("status", r.status);
            m.put("verified", r.verified);
            m.put("createdAt", r.createdAt.toString());
            List<Map<String, String>> media = new ArrayList<>();
            for (String u : r.media) media.add(Map.of("url", u, "type", isVideo(u) ? "video" : "image"));
            m.put("media", media);
            out.add(m);
        }
        return out;
    }

    @PutMapping("/api/admin/reviews/{id}/status")
    @Transactional
    public Map<String, Object> status(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id, @RequestBody StatusBody b) {
        auth.admin(h);
        if (b.status() == null || !List.of("PENDING", "APPROVED", "HIDDEN").contains(b.status())) bad("Status must be PENDING, APPROVED or HIDDEN");
        Review r = reviews.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
        r.status = b.status();
        reviews.save(r);
        return Map.of("id", r.id, "status", r.status);
    }

    @DeleteMapping("/api/admin/reviews/{id}")
    @Transactional
    public Map<String, Boolean> delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) throws IOException {
        auth.admin(h);
        Review r = reviews.findById(id).orElse(null);
        if (r != null) {
            Path dir = reviewDir();
            for (String url : r.media) {
                if (MEDIA_URL.matcher(url).matches()) { try { Files.deleteIfExists(dir.resolve(url.substring("/uploads/reviews/".length()))); } catch (IOException ignored) { } }
            }
            reviews.delete(r);
        }
        return Map.of("deleted", true);
    }
}
