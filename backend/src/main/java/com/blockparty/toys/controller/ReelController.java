package com.blockparty.toys.controller;

import com.blockparty.toys.model.Reel;
import com.blockparty.toys.repository.ReelRepository;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reels")
public class ReelController {

    private final ReelRepository repo;

    public ReelController(ReelRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public List<Reel> list() {
        return repo.findByActiveTrueOrderByIdDesc();
    }
}
