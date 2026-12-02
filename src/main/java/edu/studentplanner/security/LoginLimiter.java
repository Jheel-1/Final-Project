package edu.studentplanner.security;

import edu.studentplanner.api.ApiException;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Bounded, in-memory rate limit for this single-instance class demonstration. */
@Component
public class LoginLimiter {
    private record Attempt(long start, int count) {}
    private final Map<String, Attempt> attempts = new HashMap<>();
    public synchronized void check(String address) {
        long now = System.currentTimeMillis();
        attempts.entrySet().removeIf(entry -> now - entry.getValue().start() > 300_000);
        Attempt attempt = attempts.get(address);
        if (attempt != null && attempt.count() >= 20) throw new ApiException(429, "Too many sign-in attempts. Try again in five minutes.");
        if (attempt == null && attempts.size() >= 10_000) throw new ApiException(429, "Please try again later.");
        attempts.put(address, attempt == null ? new Attempt(now, 1) : new Attempt(attempt.start(), attempt.count() + 1));
    }
}
