package com.demo.captcha.store;

import com.demo.captcha.model.CaptchaInfo;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LocalCaptchaStore implements CaptchaStore {

    private final Map<String, CaptchaInfo> store =
            new ConcurrentHashMap<>();

    @Override
    public void save(
            String key,
            CaptchaInfo value,
            Duration ttl) {

        store.put(key, value);
    }

    @Override
    public CaptchaInfo get(String key) {
        return store.get(key);
    }

    @Override
    public void remove(String key) {
        store.remove(key);
    }
}
