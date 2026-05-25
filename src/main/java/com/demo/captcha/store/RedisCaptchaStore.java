package com.demo.captcha.store;

import com.demo.captcha.model.CaptchaInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import java.time.Duration;

@RequiredArgsConstructor
public class RedisCaptchaStore implements CaptchaStore {

    private final RedisTemplate<String, Object> redisTemplate;

    @Override
    public void save(
            String key,
            CaptchaInfo value,
            Duration ttl) {

        redisTemplate.opsForValue()
                .set(key, value, ttl);
    }

    @Override
    public CaptchaInfo get(String key) {

        Object value = redisTemplate.opsForValue().get(key);

        if (value == null) {
            return null;
        }

        return (CaptchaInfo) value;
    }

    @Override
    public void remove(String key) {
        redisTemplate.delete(key);
    }
}
