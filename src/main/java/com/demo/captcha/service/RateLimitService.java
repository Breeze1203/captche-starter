package com.demo.captcha.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 简易 IP 频率限制（生产环境用 Redis + Lua 脚本替换）
 *
 * 规则：
 *   同一 IP 在 10 分钟内验证失败 ≥ 5 次 → 封锁 10 分钟
 *   同一 IP 在 1 分钟内请求验证码 ≥ 20 次 → 封锁 5 分钟
 */
@Slf4j
@Service
public class RateLimitService {

    // 失败次数窗口：10 分钟
    private static final long FAIL_WINDOW_MS   = 10 * 60 * 1000L;
    private static final int  FAIL_MAX          = 5;
    private static final long FAIL_BLOCK_MS     = 10 * 60 * 1000L;

    // 生成频率窗口：1 分钟
    private static final long GEN_WINDOW_MS     = 60 * 1000L;
    private static final int  GEN_MAX           = 20;
    private static final long GEN_BLOCK_MS      = 5 * 60 * 1000L;


    private final ConcurrentHashMap<String, IpRecord> failRecords = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, IpRecord> genRecords  = new ConcurrentHashMap<>();

    /** 检查是否允许生成验证码 */
    public boolean allowGenerate(String ip) {
        return check(genRecords, ip, GEN_WINDOW_MS, GEN_MAX, GEN_BLOCK_MS, "生成");
    }

    /** 检查是否允许发起验证 */
    public boolean allowVerify(String ip) {
        return check(failRecords, ip, FAIL_WINDOW_MS, FAIL_MAX, FAIL_BLOCK_MS, "验证");
    }

    /** 记录验证失败 */
    public void recordFail(String ip) {
        failRecords.compute(ip, (k, r) -> {
            long now = System.currentTimeMillis();
            if (r == null || now - r.windowStart > FAIL_WINDOW_MS) {
                return new IpRecord(1, now, 0);
            }
            r.count++;
            if (r.count >= FAIL_MAX) {
                r.blockedUntil = now + FAIL_BLOCK_MS;
                log.warn("IP {} 验证失败 {} 次，封锁 10 分钟", ip, r.count);
            }
            return r;
        });
    }

    private boolean check(ConcurrentHashMap<String, IpRecord> map, String ip,
                           long windowMs, int max, long blockMs, String action) {
        long now = System.currentTimeMillis();
        IpRecord r = map.compute(ip, (k, record) -> {
            if (record == null || now - record.windowStart > windowMs) {
                return new IpRecord(1, now, 0);
            }
            if (record.blockedUntil > now) return record; // 还在封锁期
            record.count++;
            if (record.count > max) {
                record.blockedUntil = now + blockMs;
                log.warn("IP {} {} 频率过高，临时封锁", ip, action);
            }
            return record;
        });

        if (r.blockedUntil > now) {
            long remaining = (r.blockedUntil - now) / 1000;
            log.debug("IP {} 被限流（{}），剩余 {}s", ip, action, remaining);
            return false;
        }
        return true;
    }

    /** 可变记录类（非 record，需要修改字段） */
    private static class IpRecord {
        int  count;
        long windowStart;
        long blockedUntil;

        IpRecord(int count, long windowStart, long blockedUntil) {
            this.count = count;
            this.windowStart = windowStart;
            this.blockedUntil = blockedUntil;
        }
    }
}
