package com.demo.captcha.service;

import com.demo.captcha.model.CaptchaInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 验证码核心服务（生产级图案版）
 *
 * 改进点：
 *  1. 背景图：真实图片（本地/Unsplash/兜底渐变），见 ImageSourceService
 *  2. 拼图形状：标准贝塞尔曲线凸起，四边各有凹凸
 *  3. 光影：缺口内阴影 + 高光描边，碎片立体边缘
 *  4. 碎片：边缘反射光，增加真实感
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CaptchaService {

    private final ImageSourceService imageSourceService;

    // ---- 尺寸常量 ----
    static final int BG_WIDTH   = 320;
    static final int BG_HEIGHT  = 160;
    static final int PIECE_SIZE = 55;   // 拼图块尺寸（比 Demo 版稍大，更易操作）
    static final int NOTCH      = 9;    // 贝塞尔凸起幅度

    // ---- 验证容差 ----
    private static final int TOLERANCE = 10;

    /**
     * 内存 Map 模拟 Redis
     * 生产环境替换为：redisTemplate.opsForValue().set(key, value, 60, TimeUnit.SECONDS)
     */
    private final Map<String, CaptchaInfo> store = new ConcurrentHashMap<>();

    // ===================================================
    // 1. 生成
    // ===================================================

    public Map<String, String> generate() throws Exception {
        Random random = new Random();

        // 1-1. 确定拼图位置（留边距，避免贴边导致形状不完整）
        int margin = NOTCH + 4;
        int targetX = (80 + margin) + random.nextInt(BG_WIDTH - PIECE_SIZE - 100 - margin * 2);
        int pieceY  = margin + random.nextInt(BG_HEIGHT - PIECE_SIZE - margin * 2);

        // 1-2. 获取背景图（三级来源：本地 → Unsplash → 程序生成）
        BufferedImage bgImage = imageSourceService.getBackground(random);

        // 1-3. 裁出拼图碎片（像素级复制）
        BufferedImage pieceImage = new BufferedImage(
                PIECE_SIZE + NOTCH * 2,  // 给凸起留空间
                PIECE_SIZE + NOTCH * 2,
                BufferedImage.TYPE_INT_ARGB);
        cutPiece(bgImage, pieceImage, targetX, pieceY);

        // 1-4. 在背景缺口处绘制阴影
        drawHoleShadow(bgImage, targetX, pieceY);

        // 1-5. Base64 编码
        String bgBase64    = toBase64(bgImage, "PNG");
        String pieceBase64 = toBase64(pieceImage, "PNG");

        // 1-6. 存储（生产换 Redis TTL 60s）
        String captchaId = UUID.randomUUID().toString().replace("-", "");
        store.put(captchaId, new CaptchaInfo(targetX, System.currentTimeMillis(), false));

        log.info("生成验证码 id={} targetX={} pieceY={}", captchaId, targetX, pieceY);

        Map<String, String> result = new HashMap<>();
        result.put("captchaId",   captchaId);
        result.put("bgBase64",    "data:image/png;base64," + bgBase64);
        result.put("pieceBase64", "data:image/png;base64," + pieceBase64);
        result.put("pieceY",      String.valueOf(pieceY - NOTCH));  // 碎片画布比实际大 NOTCH，偏移补偿
        result.put("pieceSize",   String.valueOf(PIECE_SIZE + NOTCH * 2));
        return result;
    }

    // ===================================================
    // 2. 验证
    // ===================================================

    public boolean verify(String captchaId, int userX) {
        CaptchaInfo info = store.get(captchaId);
        if (info == null) {
            log.warn("验证码不存在: {}", captchaId);
            return false;
        }
        if (info.isExpired()) {
            store.remove(captchaId);
            log.warn("验证码已过期: {}", captchaId);
            return false;
        }
        if (info.isUsed()) {
            log.warn("验证码已使用（防重放）: {}", captchaId);
            return false;
        }

        info.setUsed(true);
        store.remove(captchaId);

        int diff = Math.abs(userX - info.getTargetX());
        boolean success = diff <= TOLERANCE;
        log.info("验证 id={} userX={} targetX={} diff={} result={}",
                captchaId, userX, info.getTargetX(), diff, success ? "PASS" : "FAIL");
        return success;
    }

    // ===================================================
    // 3. 拼图形状：标准贝塞尔四凸起
    // ===================================================

    /**
     * 构造标准拼图路径
     *
     * 形状说明（从左上角顺时针）：
     *   上边：中间向上凸起（凸）
     *   右边：中间向右凸起（凸）
     *   下边：中间向下凹陷（凹，与相邻块的上边凸起配合）
     *   左边：中间向左凹陷（凹）
     *
     * @param x      左上角 X
     * @param y      左上角 Y
     * @param size   边长
     * @param notch  凸起幅度（正数）
     * @param forCanvas  true = 在 piece 画布上绘制（坐标从 notch,notch 出发）
     */
    private GeneralPath buildPuzzlePath(int x, int y, int size, int notch) {
        int half = size / 2;
        GeneralPath p = new GeneralPath();

        // —— 上边（含向上凸起）——
        p.moveTo(x, y);
        p.lineTo(x + half - notch, y);
        // 上凸：控制点在 y - notch 处
        p.curveTo(x + half - notch, y - notch,
                  x + half + notch, y - notch,
                  x + half + notch, y);
        p.lineTo(x + size, y);

        // —— 右边（含向右凸起）——
        p.lineTo(x + size, y + half - notch);
        p.curveTo(x + size + notch, y + half - notch,
                  x + size + notch, y + half + notch,
                  x + size,         y + half + notch);
        p.lineTo(x + size, y + size);

        // —— 下边（向下凹陷，控制点在 y+size+notch 处）——
        p.lineTo(x + half + notch, y + size);
        p.curveTo(x + half + notch, y + size + notch,
                  x + half - notch, y + size + notch,
                  x + half - notch, y + size);
        p.lineTo(x, y + size);

        // —— 左边（向左凹陷）——
        p.lineTo(x, y + half + notch);
        p.curveTo(x - notch, y + half + notch,
                  x - notch, y + half - notch,
                  x,         y + half - notch);
        p.lineTo(x, y);
        p.closePath();
        return p;
    }

    // ===================================================
    // 4. 裁剪碎片（像素复制 + 立体描边）
    // ===================================================

    /**
     * 从背景图裁出拼图碎片
     * pieceImage 画布比 PIECE_SIZE 大 NOTCH*2，给四周凸起留空间
     */
    private void cutPiece(BufferedImage bg, BufferedImage piece, int px, int py) {
        Graphics2D g = piece.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // 在 piece 画布上，从 (NOTCH, NOTCH) 开始绘制形状（留出凸起空间）
        GeneralPath clipPath = buildPuzzlePath(NOTCH, NOTCH, PIECE_SIZE, NOTCH);

        // —— 像素裁剪：复制背景对应区域 ——
        g.setClip(clipPath);
        // 偏移：背景坐标 (px, py) 对应画布 (NOTCH, NOTCH)
        g.drawImage(bg, NOTCH - px, NOTCH - py, null);
        g.setClip(null);

        // 边缘描边和高光已去除，碎片仅保留图像内容本身

        g.dispose();
    }

    // ===================================================
    // 5. 缺口阴影（背景上的凹陷效果）
    // ===================================================

    private void drawHoleShadow(BufferedImage bg, int px, int py) {
        Graphics2D g = bg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        GeneralPath hole = buildPuzzlePath(px, py, PIECE_SIZE, NOTCH);

        // 层 1：深色半透明填充（主阴影）
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(hole);

        // 层 2：内部渐变模拟凹陷深度（用叠加半透明实现）
        g.setColor(new Color(0, 0, 0, 40));
        GeneralPath innerHole = buildPuzzlePath(px + 2, py + 2, PIECE_SIZE - 4, NOTCH - 1);
        g.fill(innerHole);

        // 层 3：外边框（缺口轮廓线）
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0, 0, 0, 80));
        g.draw(hole);

        // 层 4：顶部和左侧高光（模拟光源，让缺口看起来是"凹进去"的）
        g.setStroke(new BasicStroke(1.0f));
        g.setColor(new Color(255, 255, 255, 90));
        GeneralPath topLight = new GeneralPath();
        topLight.moveTo(px, py + PIECE_SIZE / 2.0);
        topLight.lineTo(px, py);
        topLight.lineTo(px + PIECE_SIZE / 2.0, py);
        g.draw(topLight);

        // 层 5：底部和右侧暗边（加深阴影侧）
        g.setColor(new Color(0, 0, 0, 50));
        GeneralPath bottomDark = new GeneralPath();
        bottomDark.moveTo(px + PIECE_SIZE / 2.0, py + PIECE_SIZE);
        bottomDark.lineTo(px + PIECE_SIZE, py + PIECE_SIZE);
        bottomDark.lineTo(px + PIECE_SIZE, py + PIECE_SIZE / 2.0);
        g.draw(bottomDark);

        g.dispose();
    }

    // ===================================================
    // 工具
    // ===================================================
    private String toBase64(BufferedImage image, String format) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, format, baos);
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    /** 清理过期条目（可配合 @Scheduled 定时调用） */
    public void cleanExpired() {
        int before = store.size();
        store.entrySet().removeIf(e -> e.getValue().isExpired());
        log.debug("清理过期验证码：{} → {}", before, store.size());
    }
}
