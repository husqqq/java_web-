package edu.course.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

final class Tokens {
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final Base64.Encoder ENCODER=Base64.getUrlEncoder().withoutPadding();

    static String create() {
        byte[] token=new byte[32];
        RANDOM.nextBytes(token);
        return ENCODER.encodeToString(token);
    }
    static String hash(String token) {
        try {
            return ENCODER.encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("无法计算会话令牌哈希",error);
        }
    }
}
