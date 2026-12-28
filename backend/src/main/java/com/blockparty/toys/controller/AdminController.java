package com.blockparty.toys.controller;

import com.blockparty.toys.model.AppUser;
import com.blockparty.toys.model.Category;
import com.blockparty.toys.model.Enquiry;
import com.blockparty.toys.model.Order;
import com.blockparty.toys.model.Reel;
import com.blockparty.toys.model.StockLog;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.model.ToyColor;
import com.blockparty.toys.repository.CategoryRepository;
import com.blockparty.toys.repository.EnquiryRepository;
import com.blockparty.toys.repository.OrderRepository;
import com.blockparty.toys.repository.ReelRepository;
import com.blockparty.toys.repository.StockLogRepository;
import com.blockparty.toys.repository.ToyRepository;
import com.blockparty.toys.repository.UserRepository;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.NotifyService;
import com.blockparty.toys.service.StockService;

import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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
import java.time.Instant;
import java.util.*;

/** Admin-only API: toys, inventory, photo upload and orders. Every method checks the admin token. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final List<String> STATUSES =
        List.of("PLACED", "PAYMENT_PENDING", "PAID", "SHIPPED", "DELIVERED", "CANCELLED");

    private final ToyRepository toys;
    private final OrderRepository orders;
    private final EnquiryRepository enquiries;
    private final UserRepository users;
    private final ReelRepository reels;
    private final StockService stockSvc;
    private final StockLogRepository slogs;
    private final CategoryRepository categories;
    private static final BCryptPasswordEncoder ENC = new BCryptPasswordEncoder();

    public record NewAdmin(String name, String email, String phone, String password) {}
    private final Auth auth;
    private final String uploadDir;

    private final NotifyService notifier;

    public AdminController(ToyRepository toys, OrderRepository orders, EnquiryRepository enquiries, UserRepository users, ReelRepository reels, StockService stockSvc, StockLogRepository slogs, CategoryRepository categories, Auth auth,
                           NotifyService notifier,
                           @org.springframework.beans.factory.annotation.Value("${app.upload-dir:uploads}") String uploadDir) {
        this.notifier = notifier;
        this.toys = toys;
        this.orders = orders;
        this.enquiries = enquiries;
        this.users = users;
        this.reels = reels;
        this.stockSvc = stockSvc;
        this.slogs = slogs;
        this.categories = categories;
        this.auth = auth;
        this.uploadDir = uploadDir;
    }

    @GetMapping("/toys")
    public List<Toy> allToys(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return toys.findAll(Sort.by("id"));
    }

    @PostMapping("/toys")
    @Transactional
    public Toy create(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Toy in) {
        AppUser me = auth.admin(h);
        Toy t = new Toy();
        apply(t, in);
        Toy saved = toys.save(t);
        stockSvc.log(saved, saved.stock, "ADMIN_ADJUST", null, me.email);
        return saved;
    }

    @PutMapping("/toys/{id}")
    @Transactional
    public Toy update(@RequestHeader(value = "Authorization", required = false) String h,
                      @PathVariable Long id, @RequestBody Toy in) {
        AppUser me = auth.admin(h);
        Toy t = toys.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Toy not found"));
        int before = t.stock;
        apply(t, in);
        stockSvc.log(t, t.stock - before, "ADMIN_ADJUST", null, me.email);
        return t;
    }

    @PutMapping("/toys/{id}/stock")
    @Transactional
    public Toy stock(@RequestHeader(value = "Authorization", required = false) String h,
                     @PathVariable Long id, @RequestBody Map<String, Integer> body) {
        AppUser me = auth.admin(h);
        Integer s = body.get("stock");
        if (s == null || s < 0) bad("Stock must be 0 or more");
        Toy t = toys.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Toy not found"));
        stockSvc.set(t, s, "ADMIN_ADJUST", null, me.email);
        return t;
    }

    @DeleteMapping("/toys/{id}")
    public void delete(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        toys.deleteById(id);
    }

    @PostMapping("/upload")
    public Map<String, String> upload(@RequestHeader(value = "Authorization", required = false) String h,
                                      @RequestParam("file") MultipartFile f) throws IOException {
        auth.admin(h);
        String ext = StringUtils.getFilenameExtension(f.getOriginalFilename());
        ext = ext == null ? "" : ext.toLowerCase();
        String type = f.getContentType() == null ? "" : f.getContentType();
        boolean video = List.of("mp4", "webm").contains(ext) && type.startsWith("video/");
        boolean image = List.of("jpg", "jpeg", "png", "webp", "gif").contains(ext) && type.startsWith("image/");
        if (!video && !image) bad("Upload a JPG, PNG, WEBP or GIF photo, or an MP4 or WEBM video");
        if (image && f.getSize() > 5_000_000) bad("Photos must be under 5 MB");
        Path dir = Paths.get(uploadDir).toAbsolutePath();
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + "." + ext;
        f.transferTo(dir.resolve(name));
        return Map.of("url", "/uploads/" + name);
    }

    @GetMapping("/orders")
    public List<Order> allOrders(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return orders.findAllByOrderByCreatedAtDesc();
    }

    @PutMapping("/orders/{id}/status")
    @Transactional
    public Order status(@RequestHeader(value = "Authorization", required = false) String h,
                        @PathVariable String id, @RequestBody Map<String, String> body) {
        AppUser me = auth.admin(h);
        String s = body.get("status");
        if (!STATUSES.contains(s)) bad("Unknown status");
        Order o = orders.findWithLockById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if ("CANCELLED".equals(o.status)) bad("A cancelled order cannot be reopened. Please create a new order.");
        if ("CANCELLED".equals(s)) { // put the stock back
            for (Order.Line l : o.items) toys.findById(l.toyId).ifPresent(t -> stockSvc.change(t, l.color, l.qty, "CANCEL_RESTOCK", o.id, me.email));
        }
        if ("RETURNED".equals(o.status)) bad("This order has been returned, so its status can no longer be changed");
        Instant now = Instant.now();
        if ("SHIPPED".equals(s) && o.shippedAt == null) o.shippedAt = now;
        if ("DELIVERED".equals(s)) { if (o.shippedAt == null) o.shippedAt = now; if (o.deliveredAt == null) o.deliveredAt = now; }
        if ("CANCELLED".equals(s) && !"CANCELLED".equals(o.status)) o.cancelledAt = now;
        o.status = s;
        if ("SHIPPED".equals(s) || "DELIVERED".equals(s)) notifier.order(o.id, s);
        return o;
    }

    @GetMapping("/enquiries")
    public List<Enquiry> allEnquiries(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return enquiries.findAllByOrderByCreatedAtDesc();
    }

    @PutMapping("/enquiries/{id}/status")
    @Transactional
    public Enquiry enquiryStatus(@RequestHeader(value = "Authorization", required = false) String h,
                                 @PathVariable Long id, @RequestBody Map<String, String> body) {
        auth.admin(h);
        String s = body.get("status");
        if (!List.of("NEW", "IN_PROGRESS", "RESOLVED", "DONE").contains(s)) bad("Unknown status");
        Enquiry e = enquiries.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enquiry not found"));
        e.status = s;
        return e;
    }

    /** Everyone with an account (passwords and tokens are never sent). */
    @GetMapping("/users")
    public List<AppUser> allUsers(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return users.findAll(Sort.by("id"));
    }

    /** Only an existing admin can create another admin. */
    @PostMapping("/admins")
    @Transactional
    public AppUser addAdmin(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody NewAdmin r) {
        auth.admin(h);
        if (r.name() == null || r.name().trim().length() < 2) bad("Enter the admin's name");
        String email = r.email() == null ? "" : r.email().trim().toLowerCase();
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) bad("Enter a valid email");
        if (r.phone() != null && !r.phone().isBlank() && !r.phone().trim().matches("[6-9]\\d{9}")) bad("Enter a 10-digit mobile number");
        if (r.password() == null || r.password().length() < 8) bad("Password must be at least 8 characters");
        if (users.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "This email already has an account. Use \"Make admin\" in the list instead.");
        AppUser u = new AppUser();
        u.name = r.name().trim();
        u.email = email;
        u.phone = r.phone() == null ? "" : r.phone().trim();
        u.passwordHash = ENC.encode(r.password());
        u.role = "ADMIN";
        u.token = Auth.newToken();
        return users.save(u);
    }

    /** Make a customer an admin, or take admin access away. You cannot change your own role. */
    @PutMapping("/users/{id}/role")
    @Transactional
    public AppUser setRole(@RequestHeader(value = "Authorization", required = false) String h,
                           @PathVariable Long id, @RequestBody Map<String, String> body) {
        AppUser me = auth.admin(h);
        String role = body.get("role");
        if (!List.of("ADMIN", "CUSTOMER").contains(role)) bad("Unknown role");
        AppUser u = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (u.id.equals(me.id)) bad("You cannot change your own role");
        u.role = role;
        u.token = Auth.newToken(); // signs them out so the new access starts clean
        return u;
    }

    @GetMapping("/reels")
    public List<Reel> allReels(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return reels.findAllByOrderByIdDesc();
    }

    @PostMapping("/reels")
    @Transactional
    public Reel addReel(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Reel in) {
        auth.admin(h);
        if (blank(in.title)) bad("Enter a title");
        if (blank(in.videoUrl) || !(in.videoUrl.startsWith("/uploads/") || in.videoUrl.startsWith("https://"))) {
            bad("Upload a video, or paste a link that starts with https://");
        }
        Reel r = new Reel();
        r.title = in.title.trim();
        r.videoUrl = in.videoUrl.trim();
        r.toyId = in.toyId;
        r.active = true;
        return reels.save(r);
    }

    @PutMapping("/reels/{id}/active")
    @Transactional
    public Reel reelActive(@RequestHeader(value = "Authorization", required = false) String h,
                           @PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        auth.admin(h);
        Reel r = reels.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found"));
        r.active = Boolean.TRUE.equals(body.get("active"));
        return r;
    }

    @DeleteMapping("/reels/{id}")
    public void deleteReel(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        reels.deleteById(id);
    }

    @GetMapping("/stock-log")
    public List<StockLog> stockLog(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return slogs.findTop500ByOrderByIdDesc();
    }

    private void apply(Toy t, Toy in) {
        if (in.name == null || in.name.isBlank()) bad("Name is required");
        if (in.price < 0) bad("Selling price must be 0 or more");
        if (in.mrp > 0 && in.mrp < in.price) bad("MRP must be greater than or equal to selling price");
        if (in.stock < 0) bad("Stock must be 0 or more");
        if (in.max < in.min) bad("Max age must be at least the min age");
        t.name = in.name.trim();
        t.sku = blank(in.sku) ? null : in.sku.trim();
        if (blank(in.videoUrl)) {
            t.videoUrl = null;
        } else {
            String v = in.videoUrl.trim();
            if (!(v.startsWith("/uploads/") || v.startsWith("https://"))) bad("The video link must start with https:// or be an uploaded video");
            t.videoUrl = v;
        }
        t.emoji = blank(in.emoji) ? "🧸" : in.emoji.trim();
        t.min = in.min;
        t.max = in.max;
        t.price = in.price;
        if (in.costPrice < 0) bad("Cost price must be 0 or more");
        t.costPrice = in.costPrice;
        if (in.weightGrams < 0 || in.weightGrams > 100_000) bad("Weight must be between 0 and 100000 grams");
        t.weightGrams = in.weightGrams;
        t.mrp = in.mrp > 0 ? in.mrp : in.price;
        t.color = blank(in.color) ? "#ffd6e0" : in.color.trim();
        t.trending = in.trending;
        if (blank(in.category)) bad("Choose a category");
        Category mainCat = categories.findByNameIgnoreCaseAndParentIdIsNull(in.category.trim())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a category from the list"));
        t.category = mainCat.name;
        if (blank(in.subCategory)) {
            t.subCategory = null;
        } else {
            Category sc = categories.findByNameIgnoreCaseAndParentId(in.subCategory.trim(), mainCat.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a sub-category from the list"));
            t.subCategory = sc.name;
        }
        t.brand = blank(in.brand) ? null : in.brand.trim();
        t.description = in.description == null ? "" : in.description.trim();
        if (in.gstRate < 0 || in.gstRate > 40) bad("GST must be between 0 and 40");
        t.gstRate = in.gstRate;
        t.stock = in.stock;
        t.colors.clear();
        if (in.colors != null) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (ToyColor c : in.colors) {
                if (c == null || blank(c.name)) continue;
                ToyColor n = new ToyColor();
                n.name = c.name.trim();
                if (!seen.add(n.name.toLowerCase())) bad("Colour \"" + n.name + "\" is listed twice");
                if (c.stock < 0) bad("Stock of " + n.name + " must be 0 or more");
                n.stock = c.stock;
                n.hex = blank(c.hex) || !c.hex.trim().matches("#[0-9a-fA-F]{3,8}") ? "#cccccc" : c.hex.trim();
                n.setImages(c.getImages());
                t.colors.add(n);
            }
            if (!t.colors.isEmpty()) t.stock = t.colors.stream().mapToInt(x -> x.stock).sum(); // total of all colours
        }
        t.active = in.active;
        t.features.clear();
        if (in.features != null) in.features.stream().filter(x -> !blank(x)).map(String::trim).forEach(t.features::add);
        t.images.clear();
        if (in.images != null) in.images.stream().filter(x -> !blank(x)).map(String::trim).forEach(t.images::add);
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static void bad(String m) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
