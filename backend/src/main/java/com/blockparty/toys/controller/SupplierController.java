package com.blockparty.toys.controller;

import com.blockparty.toys.model.Supplier;
import com.blockparty.toys.repository.SupplierRepository;
import com.blockparty.toys.security.Auth;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/suppliers")
public class SupplierController {
    private final SupplierRepository repo;
    private final Auth auth;

    public SupplierController(SupplierRepository repo, Auth auth) {
        this.repo = repo;
        this.auth = auth;
    }

    @GetMapping
    public List<Supplier> list(@RequestHeader(value = "Authorization", required = false) String h) {
        auth.admin(h);
        return repo.findAll();
    }

    @PostMapping
    public Supplier add(@RequestHeader(value = "Authorization", required = false) String h, @RequestBody Supplier s) {
        auth.admin(h);
        if (s.name == null || s.name.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supplier name is required");
        s.id = null;
        return repo.save(s);
    }

    @DeleteMapping("/{id}")
    public Map<String, Boolean> remove(@RequestHeader(value = "Authorization", required = false) String h, @PathVariable Long id) {
        auth.admin(h);
        repo.deleteById(id);
        return Map.of("ok", true);
    }
}
