package com.demo.captcha.limiter;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.time.Duration;

@RequiredArgsConstructor
public class RedisRateLimitStore
        implements RateLimitStore {

    private final StringRedisTemplate redisTemplate;

    @Override
    public long increment(
            String key,
            Duration duration) {

        Long value = redisTemplate.opsForValue()
                .increment(key);

        if (value != null && value == 1) {
            redisTemplate.expire(key, duration);
        }

        return value == null ? 0 : value;
    }

    @Override
    public void reset(String key) {
        redisTemplate.delete(key);
    }
}
