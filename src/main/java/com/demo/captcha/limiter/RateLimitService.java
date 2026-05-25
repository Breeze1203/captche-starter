package com.demo.captcha.limiter;

import java.time.Duration;

public class RateLimitService {

    private final RateLimitStore store;

    public RateLimitService(RateLimitStore store) {
        this.store = store;
    }

    public boolean tryAcquire(
            String key,
            int limit,
            Duration duration) {
        long current =
                store.increment(key, duration);
        return current <= limit;
    }
}
