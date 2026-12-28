package com.blockparty.toys.service;

import com.blockparty.toys.repository.ReviewRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Reviews no longer wait for approval: publishes any that were still waiting. */
@Component
public class PublishPendingReviews implements ApplicationRunner {
    private final ReviewRepository reviews;

    public PublishPendingReviews(ReviewRepository reviews) { this.reviews = reviews; }

    @Override
    public void run(ApplicationArguments args) {
        for (var r : reviews.findAll()) {
            if ("PENDING".equals(r.status)) { r.status = "APPROVED"; reviews.save(r); }
        }
    }
}
