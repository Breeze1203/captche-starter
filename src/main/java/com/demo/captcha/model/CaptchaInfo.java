package com.demo.captcha.model;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 服务端存储的验证码数据（不暴露给前端）
 * 生产环境应存入 Redis，设置 TTL
 */
@Data
@AllArgsConstructor
public class CaptchaInfo {

    /** 拼图缺口的正确 X 坐标 */
    private int targetX;

    /** 创建时间（毫秒），用于过期校验 */
    private long createTime;

    /** 是否已使用（防重放攻击） */
    private boolean used;

    /** 验证码有效期：60 秒 */
    public static final long EXPIRE_MS = 60_000L;

    public boolean isExpired() {
        return System.currentTimeMillis() - createTime > EXPIRE_MS;
    }
}
