package com.blockparty.toys.controller;

import com.blockparty.toys.service.PincodeService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** Checkout asks this to fill city and state from the pincode. "valid": null means we could not check, so nothing is blocked. */
@RestController
public class PincodeController {

    private final PincodeService pins;

    public PincodeController(PincodeService pins) { this.pins = pins; }

    @GetMapping("/api/pincode/{pin}")
    public Map<String, Object> pin(@PathVariable String pin) {
        Map<String, Object> m = new LinkedHashMap<>();
        PincodeService.Info i = pins.lookup(pin);
        m.put("valid", i == null ? null : i.valid());
        m.put("city", i == null ? "" : i.city());
        m.put("state", i == null ? "" : i.state());
        return m;
    }
}
