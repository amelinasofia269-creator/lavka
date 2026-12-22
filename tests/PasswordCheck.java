package ru.college.lavka;

import java.security.MessageDigest;

public class PasswordCheck {
    public static void main(String[] args) {
        byte[] salt = Passwords.salt();
        byte[] hash = Passwords.hash("Тест-12345", salt);
        if (!MessageDigest.isEqual(hash, Passwords.hash("Тест-12345", salt))
                || MessageDigest.isEqual(hash, Passwords.hash("Тест-12346", salt))
                || MessageDigest.isEqual(hash, Passwords.hash("Тест-12345", Passwords.salt()))) {
            throw new AssertionError();
        }
        System.out.println("PASS: password match, mismatch and different salts");
    }
}
