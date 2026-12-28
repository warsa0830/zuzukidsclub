package com.blockparty.toys.security;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Simple in-memory attempt counter (resets when the server restarts). */
@Component
public class RateLimiter {

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** True if "key" has already been hit max times within the last windowMs. */
    public boolean blocked(String key, int max, long windowMs) {
        Deque<Long> d = hits.get(key);
        if (d == null) return false;
        long now = System.currentTimeMillis();
        synchronized (d) {
            while (!d.isEmpty() && now - d.peekFirst() > windowMs) d.pollFirst();
            return d.size() >= max;
        }
    }

    public void hit(String key) {
        if (hits.size() > 10_000) hits.clear(); // keeps memory small
        Deque<Long> d = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (d) {
            d.addLast(System.currentTimeMillis());
            if (d.size() > 50) d.pollFirst();
        }
    }

    public void clear(String key) {
        hits.remove(key);
    }
}
