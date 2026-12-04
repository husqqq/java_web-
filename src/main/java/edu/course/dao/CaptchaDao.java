package edu.course.dao;

import edu.course.dao.Database.Jdbc;

/** DAO 层通过 JDBC 保存验证码及有效期，并在登录验证时读取并删除对应记录。 */
public final class CaptchaDao extends Jdbc {
    public record Captcha(String id, String answer, boolean expired) {}

    public void save(String browserHash,String id,String answer,int ttlSeconds) {
        execute("DELETE FROM login_captchas WHERE expires_at<=now()");
        execute("""
            INSERT INTO login_captchas (browser_hash,id,answer,expires_at)
            VALUES (?,?,?,now() + make_interval(secs => ?))
            ON CONFLICT (browser_hash) DO UPDATE SET id=excluded.id,answer=excluded.answer,
                expires_at=excluded.expires_at
            """,browserHash,id,answer,ttlSeconds);
    }
    public Captcha consume(String browserHash) {
        return one("""
            DELETE FROM login_captchas WHERE browser_hash=?
            RETURNING id, answer, expires_at<=now() AS expired
            """,row->new Captcha(row.getString("id"),row.getString("answer"),row.getBoolean("expired")),browserHash);
    }
}
