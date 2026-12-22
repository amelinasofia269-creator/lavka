package ru.college.lavka;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class Passwords {
    static byte[] salt() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    static byte[] hash(String password, byte[] salt) {
        // Supported from Android 7, including devices without PBKDF2WithHmacSHA256.
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 310000, 160);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        } finally {
            spec.clearPassword();
        }
    }
}
