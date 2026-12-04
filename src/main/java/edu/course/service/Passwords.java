package edu.course.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;


public final class Passwords {
    private static final SecureRandom RANDOM=new SecureRandom();

    public static String hash(String password) {
        byte[] salt=new byte[16];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(derive(password,salt));
    }
    static boolean matches(String password,String encoded) {
        String[] parts=encoded.split(":",2);
        byte[] salt=Base64.getDecoder().decode(parts[0]);
        byte[] expected=Base64.getDecoder().decode(parts[1]);
        return MessageDigest.isEqual(expected,derive(password,salt));
    }
    private static byte[] derive(String password,byte[] salt) {
        PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,600_000,256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("无法计算密码哈希",error);
        } finally {
            spec.clearPassword();
        }
    }
}
