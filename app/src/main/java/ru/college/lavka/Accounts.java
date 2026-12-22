package ru.college.lavka;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.security.MessageDigest;
import java.util.Locale;

final class Accounts {
    private final ShopDatabase helper;
    private final SharedPreferences prefs;

    Accounts(Context context) {
        helper = new ShopDatabase(context.getApplicationContext());
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE);
    }

    static class User {
        final long id;
        final String login;
        final boolean admin;
        User(Cursor c) {
            id = c.getLong(0);
            login = c.getString(1);
            admin = "admin".equals(c.getString(2));
        }
    }

    boolean needsSetup() {
        try (Cursor c = helper.getReadableDatabase().rawQuery("SELECT 1 FROM Users WHERE role='admin' LIMIT 1", null)) {
            return !c.moveToFirst();
        }
    }

    static User current(SQLiteDatabase db, SharedPreferences prefs) {
        long id = prefs.getLong("user", -1);
        try (Cursor c = db.rawQuery("SELECT id,login,role FROM Users WHERE id=? AND role IN ('admin','customer')",
                new String[]{Long.toString(id)})) {
            return c.moveToFirst() ? new User(c) : null;
        }
    }

    User current() { return current(helper.getReadableDatabase(), prefs); }

    boolean login(String name, String password) {
        try (Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,salt,password_hash FROM Users WHERE login=? AND role IN ('customer','admin')",
                new String[]{name.toLowerCase(Locale.ROOT)})) {
            if (!c.moveToFirst() || !MessageDigest.isEqual(c.getBlob(2), Passwords.hash(password, c.getBlob(1)))) return false;
            prefs.edit().putLong("user", c.getLong(0)).apply();
            return true;
        }
    }

    void register(String name, String password, boolean setup) {
        ContentValues values = new ContentValues();
        values.put("login", name.toLowerCase(Locale.ROOT));
        values.put("role", setup ? "admin" : "customer");
        byte[] salt = Passwords.salt();
        values.put("salt", salt);
        values.put("password_hash", Passwords.hash(password, salt));
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        long id;
        try {
            if (setup != needsSetup()) throw new IllegalStateException("Setup state changed");
            id = db.insertOrThrow("Users", null, values);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        prefs.edit().putLong("user", id).apply();
    }

    void logout() { prefs.edit().remove("user").apply(); }
    void close() { helper.close(); }
}
