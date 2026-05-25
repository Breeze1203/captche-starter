package com.demo.captcha.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 背景图来源服务
 *
 * 优先级：本地图片目录 → Unsplash API → 兜底程序生成
 *
 * 配置项（application.yml）：
 *   captcha.image.local-dir   本地图片目录（留空则跳过）
 *   captcha.image.unsplash-key Unsplash Access Key（留空则跳过）
 */
@Slf4j
@Service
public class ImageSourceService {

    @Value("${captcha.image.local-dir:}")
    private String localDir;

    @Value("${captcha.image.unsplash-key:}")
    private String unsplashKey;

    private static final int BG_WIDTH  = 320;
    private static final int BG_HEIGHT = 160;

    // 本地图片缓存列表
    private final List<File> localImages = new ArrayList<>();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @PostConstruct
    public void init() {
        if (localDir != null && !localDir.isBlank()) {
            File dir = new File(localDir);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles((d, name) ->
                        name.toLowerCase().matches(".*\\.(jpg|jpeg|png|webp)"));
                if (files != null) {
                    for (File f : files) localImages.add(f);
                }
                log.info("本地验证码图片目录加载完成，共 {} 张：{}", localImages.size(), localDir);
            } else {
                log.warn("本地图片目录不存在或非目录：{}", localDir);
            }
        }
    }

    /**
     * 获取背景图，按优先级尝试三种来源
     */
    public BufferedImage getBackground(Random random) {
        // 1. 本地图片
        if (!localImages.isEmpty()) {
            try {
                File picked = localImages.get(random.nextInt(localImages.size()));
                BufferedImage src = ImageIO.read(picked);
                if (src != null) {
                    log.debug("使用本地图片：{}", picked.getName());
                    return cropAndResize(src, BG_WIDTH, BG_HEIGHT);
                }
            } catch (IOException e) {
                log.warn("读取本地图片失败，尝试下一来源", e);
            }
        }
        // 2. Unsplash API
        if (unsplashKey != null && !unsplashKey.isBlank()) {
            try {
                BufferedImage img = fetchFromUnsplash(random);
                if (img != null) {
                    log.debug("使用 Unsplash 图片");
                    return img;
                }
            } catch (Exception e) {
                log.warn("Unsplash 请求失败，降级到程序生成", e);
            }
        }
        // 3. 兜底：程序生成渐变背景
        log.debug("使用程序生成背景");
        return generateFallbackBackground(random);
    }

    // ========== 私有：Unsplash ==========
    private BufferedImage fetchFromUnsplash(Random random) throws Exception {
        // 随机选自然/建筑/城市主题，纹理丰富易于判断位置
        String[] topics = {"nature", "architecture", "city", "travel"};
        String topic = topics[random.nextInt(topics.length)];

        String apiUrl = "https://api.unsplash.com/photos/random"
                + "?orientation=landscape&topics=" + topic
                + "&client_id=" + unsplashKey;

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(8))
                .GET()
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            log.warn("Unsplash API 返回非 200: {}", resp.statusCode());
            return null;
        }

        JsonNode root = objectMapper.readTree(resp.body());
        // regular 尺寸约 1080px，sufficient for our use
        String imgUrl = root.at("/urls/regular").asText();
        if (imgUrl.isBlank()) return null;

        BufferedImage src = ImageIO.read(new URL(imgUrl));
        return cropAndResize(src, BG_WIDTH, BG_HEIGHT);
    }

    // ========== 私有：兜底程序生成 ==========
    private static final Color[][] COLOR_SCHEMES = {
        {new Color(56, 138, 221),  new Color(181, 212, 244)},  // 蓝
        {new Color(29, 158, 117),  new Color(159, 225, 203)},  // 绿
        {new Color(216, 90,  48),  new Color(245, 196, 179)},  // 橙
        {new Color(127, 119, 221), new Color(206, 203, 246)},  // 紫
        {new Color(212, 83, 126),  new Color(244, 192, 209)},  // 粉
    };

    private BufferedImage generateFallbackBackground(Random random) {
        BufferedImage img = new BufferedImage(BG_WIDTH, BG_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        Color[] scheme = COLOR_SCHEMES[random.nextInt(COLOR_SCHEMES.length)];
        GradientPaint gp = new GradientPaint(0, 0, scheme[1], BG_WIDTH, BG_HEIGHT, scheme[0]);
        g.setPaint(gp);
        g.fillRect(0, 0, BG_WIDTH, BG_HEIGHT);

        // 随机大圆（背景层次感）
        g.setColor(new Color(255, 255, 255, 20));
        for (int i = 0; i < 8; i++) {
            int r = 30 + random.nextInt(60);
            g.fillOval(random.nextInt(BG_WIDTH) - r, random.nextInt(BG_HEIGHT) - r, r * 2, r * 2);
        }
        // 小装饰点
        g.setColor(new Color(255, 255, 255, 40));
        for (int i = 0; i < 20; i++) {
            int r = 3 + random.nextInt(8);
            g.fillOval(random.nextInt(BG_WIDTH), random.nextInt(BG_HEIGHT), r, r);
        }
        // 斜线纹理
        g.setColor(new Color(255, 255, 255, 12));
        g.setStroke(new BasicStroke(1f));
        for (int i = -BG_HEIGHT; i < BG_WIDTH; i += 18) {
            g.drawLine(i, 0, i + BG_HEIGHT, BG_HEIGHT);
        }

        g.dispose();
        return img;
    }

    // ========== 工具：等比裁中间 ==========
    /**
     * 按目标宽高比从中心裁剪，再缩放到目标尺寸
     * 使用 BICUBIC 插值保持清晰度
     */
    private BufferedImage cropAndResize(BufferedImage src, int targetW, int targetH) {
        double srcRatio = (double) src.getWidth() / src.getHeight();
        double dstRatio = (double) targetW / targetH;

        int cropW, cropH, cropX, cropY;
        if (srcRatio > dstRatio) {
            // 原图更宽，按高度裁
            cropH = src.getHeight();
            cropW = (int)(cropH * dstRatio);
            cropX = (src.getWidth() - cropW) / 2;
            cropY = 0;
        } else {
            // 原图更高，按宽度裁
            cropW = src.getWidth();
            cropH = (int)(cropW / dstRatio);
            cropX = 0;
            cropY = (src.getHeight() - cropH) / 2;
        }

        BufferedImage result = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                           RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,
                           RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, targetW, targetH,
                    cropX, cropY, cropX + cropW, cropY + cropH, null);
        g.dispose();
        return result;
    }
}
