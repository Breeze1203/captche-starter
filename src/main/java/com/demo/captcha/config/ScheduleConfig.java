package com.demo.captcha.config;

import com.demo.captcha.service.CaptchaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 定时清理过期验证码（避免内存泄漏）
 * 生产环境用 Redis TTL 自动处理，此类可直接删除
 */
@Slf4j
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class ScheduleConfig {

    private final CaptchaService captchaService;

    /** 每 5 分钟清理一次过期条目 */
    @Scheduled(fixedDelay = 5 * 60 * 1000)
    public void cleanExpiredCaptchas() {
        captchaService.cleanExpired();
    }
}
