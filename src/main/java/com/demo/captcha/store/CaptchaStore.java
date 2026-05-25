package com.demo.captcha.store;

import com.demo.captcha.model.CaptchaInfo;
import java.time.Duration;

public interface CaptchaStore {

    void save(String key, CaptchaInfo value, Duration ttl);

    CaptchaInfo get(String key);

    void remove(String key);
}
