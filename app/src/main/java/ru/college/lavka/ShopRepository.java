package ru.college.lavka;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ShopRepository {
    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ShopDatabase helper;
    private final android.content.SharedPreferences prefs;

    ShopRepository(Context context) {
        helper = new ShopDatabase(context.getApplicationContext());
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE);
    }

    static class Product {
        final int id, category, count;
        final long price;
        final String name, pack;
        final boolean available;
        final String description;

        Product(Cursor row) {
            id = row.getInt(0);
            category = row.getInt(1);
            name = row.getString(2);
            pack = row.getString(3);
            price = row.getLong(4);
            count = row.getInt(5);
            int flag = row.getColumnIndex("available");
            available = flag < 0 || row.getInt(flag) == 1;
            int details = row.getColumnIndex("description");
            description = details < 0 ? "" : row.getString(details);
        }
    }

    static class Catalog {
        final Map<Integer,String> categories = new LinkedHashMap<>();
        final List<Product> products = new ArrayList<>();
    }

    private void authorize(SQLiteDatabase db, long user, boolean admin) {
        Accounts.User current = Accounts.current(db, prefs);
        if (current == null || current.id != user || current.admin != admin) {
            throw new SecurityException("Session or role mismatch");
        }
    }

    Catalog read(Accounts.User account) {
        SQLiteDatabase db = helper.getReadableDatabase();
        long user = account.id;
        authorize(db, user, account.admin);
        Catalog result = new Catalog();
        try (Cursor rows = db.rawQuery("SELECT id,name FROM Categories ORDER BY id", null)) {
            while (rows.moveToNext()) result.categories.put(rows.getInt(0), rows.getString(1));
        }
        String sql = "SELECT p.id,p.category_id,p.name,p.pack,p.price,COALESCE(c.quantity,0),p.available,p.description " +
                "FROM Products p LEFT JOIN Cart c ON c.product_id=p.id AND c.user_id=? " +
                "WHERE p.available=1 OR EXISTS(SELECT 1 FROM Users WHERE id=?1 AND role='admin') ORDER BY p.id";
        try (Cursor rows = db.rawQuery(sql, new String[]{String.valueOf(user)})) {
            while (rows.moveToNext()) result.products.add(new Product(rows));
        }
        return result;
    }

    void change(long user, int product, int delta) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, false);
        Object[] keys = {user, product};
        db.beginTransaction();
        try {
            if (delta == 1) {
                db.execSQL("UPDATE Cart SET quantity=quantity+1 WHERE user_id=? AND product_id=?", keys);
                db.execSQL("INSERT OR IGNORE INTO Cart(user_id,product_id,quantity) VALUES(?,?,1)", keys);
            } else if (delta == -1) {
                db.execSQL("DELETE FROM Cart WHERE user_id=? AND product_id=? AND quantity=1", keys);
                db.execSQL("UPDATE Cart SET quantity=quantity-1 WHERE user_id=? AND product_id=?", keys);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    static final String REMOVE_CART_ITEM = "DELETE FROM Cart WHERE product_id=?";
    static final String REMOVE_PRODUCT = "DELETE FROM Products WHERE id=?";
    static final String REMOVE_CATEGORY = "DELETE FROM Categories WHERE id=? AND NOT EXISTS(SELECT 1 FROM Products WHERE category_id=?1)";

    void saveProduct(long user, int id, int category, String name, String pack, long price,
                     String description, boolean available) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, true);
        if (price < 1 || price > 99999999 || name.trim().isEmpty() || pack.trim().isEmpty())
            throw new IllegalArgumentException();
        android.content.ContentValues values = new android.content.ContentValues();
        values.put("category_id", category);
        values.put("name", name);
        values.put("pack", pack);
        values.put("description", description);
        values.put("available", available);
        values.put("price", price);
        db.beginTransaction();
        try {
            if (id == 0) db.insertOrThrow("Products", null, values);
            else {
                db.update("Products", values, "id=?", new String[]{Integer.toString(id)});
                if (!available) db.execSQL(REMOVE_CART_ITEM, new Object[]{id});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void deleteProduct(long user, int id) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, true);
        db.beginTransaction();
        try {
            db.execSQL(REMOVE_CART_ITEM, new Object[]{id});
            db.execSQL(REMOVE_PRODUCT, new Object[]{id});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void saveCategory(long user, int id, String name) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, true);
        if (name.trim().isEmpty()) throw new IllegalArgumentException();
        try (Cursor rows = db.rawQuery("SELECT name FROM Categories WHERE id<>?", new String[]{Integer.toString(id)})) {
            while (rows.moveToNext()) {
                if (name.equalsIgnoreCase(rows.getString(0))) throw new android.database.sqlite.SQLiteConstraintException();
            }
        }
        if (id == 0) db.execSQL("INSERT INTO Categories(name) VALUES(?)", new Object[]{name});
        else db.execSQL("UPDATE Categories SET name=? WHERE id=?", new Object[]{name,id});
    }

    boolean deleteCategory(long user, int id) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, true);
        try (android.database.sqlite.SQLiteStatement delete = db.compileStatement(REMOVE_CATEGORY)) {
            delete.bindLong(1, id);
            return delete.executeUpdateDelete() == 1;
        }
    }

    static final String CHECK_CART = "SELECT c.product_id,c.quantity,p.price,p.available FROM Cart c JOIN Products p ON p.id=c.product_id WHERE c.user_id=? ORDER BY c.product_id";
    static final String CREATE_ORDER = "INSERT INTO Orders(user_id) VALUES(?)";
    static final String COPY_ITEMS = "INSERT INTO OrderItems(order_id,product_id,quantity,price,name,pack) SELECT ?,c.product_id,c.quantity,p.price,p.name,p.pack FROM Cart c JOIN Products p ON p.id=c.product_id WHERE c.user_id=?";
    static final String CLEAR_CART = "DELETE FROM Cart WHERE user_id=?";

    long checkout(long user, List<Product> confirmed) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            authorize(db, user, false);
            if (confirmed.isEmpty()) return 0;
            int index = 0;
            try (Cursor rows = db.rawQuery(CHECK_CART, new String[]{Long.toString(user)})) {
                while (rows.moveToNext()) {
                    if (index >= confirmed.size()) return 0;
                    Product item = confirmed.get(index++);
                    if (item.id != rows.getInt(0) || item.count != rows.getInt(1)
                            || item.price != rows.getLong(2) || rows.getInt(3) != 1) return 0;
                }
            }
            if (index != confirmed.size()) return 0;
            long order;
            try (android.database.sqlite.SQLiteStatement insert = db.compileStatement(CREATE_ORDER)) {
                insert.bindLong(1, user);
                order = insert.executeInsert();
            }
            db.execSQL(COPY_ITEMS, new Object[]{order, user});
            db.execSQL(CLEAR_CART, new Object[]{user});
            db.setTransactionSuccessful();
            return order;
        } finally {
            db.endTransaction();
        }
    }

    static class Order {
        final long id;
        final String date, login;
        final int status;
        final List<Product> items = new ArrayList<>();
        long total;

        Order(Cursor row) {
            id = row.getLong(6);
            date = row.getString(7);
            login = row.getString(8);
            status = row.getInt(9);
        }
    }

    static final String HISTORY = "SELECT i.product_id,0,i.name,i.pack,i.price,i.quantity,o.id,strftime('%d.%m.%Y %H:%M',o.created_at,'localtime'),u.login,o.status FROM Orders o JOIN OrderItems i ON i.order_id=o.id JOIN Users u ON u.id=o.user_id JOIN Users viewer ON viewer.id=? WHERE viewer.role='admin' OR (viewer.role='customer' AND o.user_id=viewer.id) ORDER BY o.id DESC,i.id";
    static final String ADVANCE = "UPDATE Orders SET status=status+1 WHERE id=? AND status=? AND status<3 AND EXISTS(SELECT 1 FROM Users WHERE id=? AND role='admin')";

    List<Order> orders(Accounts.User user) {
        SQLiteDatabase db = helper.getReadableDatabase();
        authorize(db, user.id, user.admin);
        List<Order> result = new ArrayList<>();
        Order order = null;
        try (Cursor rows = db.rawQuery(HISTORY, new String[]{Long.toString(user.id)})) {
            while (rows.moveToNext()) {
                if (order == null || order.id != rows.getLong(6)) {
                    order = new Order(rows);
                    result.add(order);
                }
                Product item = new Product(rows);
                order.items.add(item);
                order.total += item.price * item.count;
            }
        }
        return result;
    }

    void advance(long user, Order order) {
        SQLiteDatabase db = helper.getWritableDatabase();
        authorize(db, user, true);
        db.execSQL(ADVANCE, new Object[]{order.id, order.status, user});
    }

    void close() { helper.close(); }
}
