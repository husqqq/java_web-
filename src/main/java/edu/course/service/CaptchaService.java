package edu.course.service;


import edu.course.dao.Database;
import edu.course.dao.CaptchaDao;
import edu.course.dao.CaptchaDao.Captcha;
import static edu.course.service.RequestSupport.*;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.*;
import javax.imageio.ImageIO;


/**
 * Model 层生成和校验验证码、验证密码、处理访客登录及待选课合并，
 * 并负责会话查询、替换和退出规则。数据库操作由 DAO 执行。
 */
public final class CaptchaService {
    public static final int CAPTCHA_TTL_SECONDS = 120;
    private static final CaptchaDao CAPTCHAS = new CaptchaDao();
    private static final SecureRandom CAPTCHA_RANDOM = new SecureRandom();

    public record CaptchaResult(String browserToken, Map<String, Object> data) {}

    public static CaptchaResult createCaptcha(String previousBrowserToken) {
        String answer = CAPTCHA_RANDOM.nextBoolean() ? "猫" : "狗";
        String id = Tokens.create();
        String browserToken = previousBrowserToken == null ? Tokens.create() : previousBrowserToken;
        byte[] png;
        try {
            png = renderCaptcha(answer);
        } catch (IOException error) {
            throw new RequestProblem(500, "验证码图片生成失败");
        }
        Database.transaction(true, () -> {
            CAPTCHAS.save(Tokens.hash(browserToken), id, answer, CAPTCHA_TTL_SECONDS);
            return null;
        });
        return new CaptchaResult(browserToken, map(
            "id", id, "image", "data:image/png;base64," + Base64.getEncoder().encodeToString(png),
            "question", "图中是猫还是狗？", "options", List.of("猫", "狗"), "expiresIn", CAPTCHA_TTL_SECONDS
        ));
    }

    public static void validateCaptcha(String browserToken, String id, String answer) {
        // 单独提交验证码消费，之后的密码验证失败也不能重用该验证码。
        Captcha challenge = browserToken == null ? null
            : Database.transaction(true, () -> CAPTCHAS.consume(Tokens.hash(browserToken)));
        require(challenge != null && !challenge.expired() && challenge.id().equals(id),
            "验证码已过期，请刷新图片");
        require(challenge.answer().equals(answer), "验证码错误，请刷新图片");
    }

    private static byte[] renderCaptcha(String answer) throws IOException {
        int width = 300, height = 170;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(247, 250, 255));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(224, 232, 246));
        g.fillRoundRect(8, 8, width - 16, height - 16, 20, 20);
        int rotation = (CAPTCHA_RANDOM.nextBoolean() ? 1 : -1) * (8 + CAPTCHA_RANDOM.nextInt(13));
        int variant = CAPTCHA_RANDOM.nextInt(3);
        g.rotate(Math.toRadians(rotation), width / 2.0, height / 2.0);
        g.translate(width / 2.0, height / 2.0);
        g.scale(0.85, 0.85);
        if (answer.equals("猫")) drawCat(g, 0, 10, variant);
        else drawDog(g, 0, 10, variant);
        g.scale(1 / 0.85, 1 / 0.85);
        g.translate(-width / 2.0, -height / 2.0);
        g.rotate(Math.toRadians(-rotation), width / 2.0, height / 2.0);
        g.setColor(new Color(120, 145, 185, 100));
        g.setStroke(new BasicStroke(2));
        for (int i = 0; i < 5; i++) g.drawLine(20, 28 + i * 27, width - 20, 18 + i * 27);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static void drawCat(Graphics2D g, int cx, int cy, int variant) {
        Color fur = new Color(variant == 0 ? 239 : 214, variant == 1 ? 181 : 201, variant == 2 ? 138 : 172);
        g.setColor(fur); g.fillOval(cx - 62, cy - 4, 124, 70); // body
        g.fillOval(cx - 49, cy - 60, 98, 92); // head
        g.fill(new Polygon(new int[]{cx - 45, cx - 40, cx - 10}, new int[]{cy - 45, cy - 87, cy - 54}, 3));
        g.fill(new Polygon(new int[]{cx + 45, cx + 40, cx + 10}, new int[]{cy - 45, cy - 87, cy - 54}, 3));
        g.setColor(Color.WHITE); g.fillOval(cx - 27, cy - 35, 18, 20); g.fillOval(cx + 9, cy - 35, 18, 20);
        g.setColor(new Color(35, 63, 95)); g.fillOval(cx - 21, cy - 29, 7, 11); g.fillOval(cx + 15, cy - 29, 7, 11);
        g.setColor(new Color(196, 91, 111)); g.fillOval(cx - 5, cy - 11, 10, 7);
        g.setColor(new Color(75, 86, 110)); g.setStroke(new BasicStroke(2));
        g.drawLine(cx - 8, cy - 8, cx - 52, cy - 2); g.drawLine(cx + 8, cy - 8, cx + 52, cy - 2);
        g.drawLine(cx - 8, cy - 3, cx - 51, cy + 10); g.drawLine(cx + 8, cy - 3, cx + 51, cy + 10);
    }

    private static void drawDog(Graphics2D g, int cx, int cy, int variant) {
        Color fur = new Color(variant == 0 ? 198 : 222, variant == 1 ? 147 : 178, variant == 2 ? 94 : 125);
        g.setColor(fur); g.fillOval(cx - 64, cy - 2, 128, 72); // body
        g.fillOval(cx - 50, cy - 58, 100, 95); // head
        g.fillOval(cx - 69, cy - 48, 37, 69); g.fillOval(cx + 32, cy - 48, 37, 69); // floppy ears
        g.setColor(Color.WHITE); g.fillOval(cx - 28, cy - 31, 17, 18); g.fillOval(cx + 11, cy - 31, 17, 18);
        g.setColor(new Color(35, 63, 95)); g.fillOval(cx - 22, cy - 25, 8, 10); g.fillOval(cx + 16, cy - 25, 8, 10);
        g.setColor(new Color(102, 71, 63)); g.fillOval(cx - 18, cy - 8, 36, 27);
        g.setColor(new Color(35, 42, 55)); g.fillOval(cx - 8, cy - 3, 16, 11);
        g.setColor(new Color(247, 190, 205)); g.fillOval(cx - 4, cy + 5, 8, 7);
    }
}
