package com.demo.captcha.controller;

import com.demo.captcha.service.CaptchaService;
import com.demo.captcha.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 验证码 REST 接口（含限流）
 *
 * GET  /api/captcha/get     → 获取验证码图片
 * POST /api/captcha/verify  → 提交验证结果
 */
@Slf4j
@RestController
@RequestMapping("/api/captcha")
@RequiredArgsConstructor
public class CaptchaController {

    private final CaptchaService    captchaService;
    private final RateLimitService  rateLimitService;

    @GetMapping("/get")
    public ResponseEntity<Map<String, Object>> getCaptcha(HttpServletRequest request) {
        String ip = getClientIp(request);
        Map<String, Object> resp = new HashMap<>();

        // 限流检查
        if (!rateLimitService.allowGenerate(ip)) {
            resp.put("code", 429);
            resp.put("msg", "请求过于频繁，请稍后再试");
            return ResponseEntity.status(429).body(resp);
        }

        try {
            Map<String, String> data = captchaService.generate();
            resp.put("code", 0);
            resp.put("data", data);
            resp.put("msg", "success");
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            log.error("生成验证码失败", e);
            resp.put("code", 500);
            resp.put("msg", "生成失败，请重试");
            return ResponseEntity.internalServerError().body(resp);
        }
    }

    @PostMapping("/verify")
    public ResponseEntity<Map<String, Object>> verify(
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {

        String ip = getClientIp(request);
        Map<String, Object> resp = new HashMap<>();

        if (!rateLimitService.allowVerify(ip)) {
            resp.put("code", 429);
            resp.put("msg", "操作过于频繁，请稍后再试");
            return ResponseEntity.status(429).body(resp);
        }

        String captchaId = (String) body.get("captchaId");
        Object xObj = body.get("x");

        if (captchaId == null || xObj == null) {
            resp.put("code", 400);
            resp.put("msg", "参数缺失");
            return ResponseEntity.badRequest().body(resp);
        }

        int userX;
        try {
            userX = ((Number) xObj).intValue();
        } catch (ClassCastException e) {
            resp.put("code", 400);
            resp.put("msg", "参数格式错误");
            return ResponseEntity.badRequest().body(resp);
        }

        boolean success = captchaService.verify(captchaId, userX);

        if (!success) {
            rateLimitService.recordFail(ip);  // 记录失败次数
        }

        resp.put("code",    success ? 0 : 1);
        resp.put("success", success);
        resp.put("msg",     success ? "验证通过" : "未对准，请重试");
        if (success) {
            // 生产环境：颁发短期验证 token，登录时一并提交
            resp.put("token", "verify-" + System.currentTimeMillis());
        }

        return ResponseEntity.ok(resp);
    }

    /**
     * 获取真实客户端 IP（兼容 Nginx 反代）
     */
    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();  // 多级代理取第一个
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank()) return ip;
        return request.getRemoteAddr();
    }
}
