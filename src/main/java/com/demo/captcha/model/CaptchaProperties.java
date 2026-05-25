package com.demo.captcha.model;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Data
@ConfigurationProperties(prefix = "captcha")
public class CaptchaProperties {

    private Image image = new Image();

    @Data
    public static class Image {
        /**
         * 本地图片目录
         */
        private String localDir;

    }

    @Data
    public static class RateLimit {

        /**
         * 是否开启限流
         */
        private boolean enabled = true;

        /**
         * 时间窗口
         */
        private Duration duration =
                Duration.ofMinutes(1);

        /**
         * 次数限制
         */
        private int limit = 5;
    }
}
