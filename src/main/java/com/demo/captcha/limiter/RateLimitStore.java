package com.demo.captcha.limiter;

import java.time.Duration;

public interface RateLimitStore {
    long increment(String key, Duration duration);
    void reset(String key);
}
