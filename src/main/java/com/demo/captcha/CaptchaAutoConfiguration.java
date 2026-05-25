package com.demo.captcha;

import com.demo.captcha.limiter.RateLimitService;
import com.demo.captcha.limiter.RateLimitStore;
import com.demo.captcha.limiter.RedisRateLimitStore;
import com.demo.captcha.model.CaptchaProperties;
import com.demo.captcha.service.CaptchaService;
import com.demo.captcha.service.ImageSourceService;
import com.demo.captcha.store.CaptchaStore;
import com.demo.captcha.store.LocalCaptchaStore;
import com.demo.captcha.store.RedisCaptchaStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
@EnableConfigurationProperties(CaptchaProperties.class)
public class CaptchaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ImageSourceService imageSourceService(
            CaptchaProperties properties) {

        return new ImageSourceService(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public CaptchaService captchaService(
            ImageSourceService imageSourceService,
            CaptchaStore store) {

        return new CaptchaService(
                imageSourceService,
                store
        );
    }

    @Bean
    @ConditionalOnClass(RedisTemplate.class)
    @ConditionalOnBean(RedisTemplate.class)
    @ConditionalOnMissingBean(CaptchaStore.class)
    public CaptchaStore redisCaptchaStore(
            RedisTemplate<String, Object> redisTemplate) {

        return new RedisCaptchaStore(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(CaptchaStore.class)
    public CaptchaStore localCaptchaStore() {

        return new LocalCaptchaStore();
    }


    @Bean
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnBean(StringRedisTemplate.class)
    @ConditionalOnMissingBean(RateLimitStore.class)
    public RateLimitStore redisRateLimitStore(
            StringRedisTemplate redisTemplate) {
        return new RedisRateLimitStore(
                redisTemplate
        );
    }

    @Bean
    @ConditionalOnMissingBean
    public RateLimitService rateLimitService(
            RateLimitStore s) {
        return new RateLimitService(s);
    }
}
