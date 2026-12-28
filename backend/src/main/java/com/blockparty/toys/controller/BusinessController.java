package com.blockparty.toys.controller;
import com.blockparty.toys.model.*;
import com.blockparty.toys.repository.*;
import com.blockparty.toys.security.Auth;
import com.blockparty.toys.service.StockService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class BusinessController {
    private final PurchaseRepository purchases; private final TransferRepository transfers; private final BankAccountRepository banks;
    private final SupplierRepository suppliers; private final ToyRepository toys; private final StockService stock; private final Auth auth;
    public BusinessController(PurchaseRepository p, TransferRepository t, BankAccountRepository b, SupplierRepository s, ToyRepository toys, StockService stock, Auth auth) {
        this.purchases = p; this.transfers = t; this.banks = b; this.suppliers = s; this.toys = toys; this.stock = stock; this.auth = auth;
    }
    private static void check(boolean ok, String msg) { if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, msg); }
    private Toy toy(Long id, String color) {
        check(id != null, "Choose a product");
        Toy t = toys.findById(id).orElse(null);
        check(t != null, "Product not found");
        check(t.colors == null || t.colors.isEmpty() || t.colorNamed(color) != null, "Enter a valid colour for this product");
        return t;
    }

    @GetMapping("/purchases") public List<Purchase> purchases(@RequestHeader("Authorization") String h) { auth.admin(h); return purchases.findAll(); }
    @Transactional @PostMapping("/purchases")
    public Purchase buy(@RequestHeader("Authorization") String h, @RequestBody Purchase p) {
        auth.admin(h);
        check(p.qty > 0 && p.unitCost >= 0, "Enter a quantity and cost");
        check(p.supplierId != null, "Choose a supplier");
        Supplier s = suppliers.findById(p.supplierId).orElse(null);
        check(s != null, "Supplier not found");
        Toy t = toy(p.toyId, p.color);
        p.id = null; p.createdAt = Instant.now(); p.supplier = s.name; p.toy = t.name;
        t.costPrice = p.unitCost;
        stock.change(t, p.color, p.qty, "PURCHASE", null, "admin");
        toys.save(t);
        return purchases.save(p);
    }

    @GetMapping("/transfers") public List<Transfer> transfers(@RequestHeader("Authorization") String h) { auth.admin(h); return transfers.findAll(); }
    @Transactional @PostMapping("/transfers")
    public Transfer move(@RequestHeader("Authorization") String h, @RequestBody Transfer m) {
        auth.admin(h);
        check(m.store != null && !m.store.isBlank() && m.qty != 0, "Enter a store and quantity");
        m.store = m.store.trim();
        Toy t = toy(m.toyId, m.color);
        ToyColor c = t.colorNamed(m.color);
        if (m.qty > 0) check(m.qty <= (c != null ? c.stock : t.stock), "Not enough stock");
        else {
            int held = transfers.findAll().stream().filter(x -> x.store.equalsIgnoreCase(m.store) && x.toyId.equals(m.toyId)
                    && String.valueOf(x.color).equalsIgnoreCase(String.valueOf(m.color))).mapToInt(x -> x.qty).sum();
            check(-m.qty <= held, "The store does not have that many");
        }
        m.id = null; m.createdAt = Instant.now(); m.toy = t.name;
        stock.change(t, m.color, -m.qty, "TRANSFER", null, "admin");
        toys.save(t);
        return transfers.save(m);
    }

    @GetMapping("/banks") public List<BankAccount> banks(@RequestHeader("Authorization") String h) { auth.admin(h); return banks.findAll(); }
    @PostMapping("/banks") public BankAccount addBank(@RequestHeader("Authorization") String h, @RequestBody BankAccount b) {
        auth.admin(h);
        check(b.bank != null && !b.bank.isBlank(), "Bank name is required");
        b.id = null;
        return banks.save(b);
    }
}
