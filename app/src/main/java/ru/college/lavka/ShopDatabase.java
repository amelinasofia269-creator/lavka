package ru.college.lavka;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

final class ShopDatabase extends SQLiteOpenHelper {
    private final Context context;

    ShopDatabase(Context context) {
        super(context, "lavka.db", null, 2);
        this.context = context;
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE Users(id INTEGER PRIMARY KEY, login TEXT NOT NULL UNIQUE COLLATE NOCASE, role TEXT NOT NULL CHECK(role IN ('guest','customer','admin')), salt BLOB, password_hash BLOB, CHECK(role='guest' OR (salt IS NOT NULL AND password_hash IS NOT NULL)))");
        db.execSQL("CREATE TABLE Categories(id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE)");
        db.execSQL("CREATE TABLE Products(id INTEGER PRIMARY KEY, category_id INTEGER NOT NULL REFERENCES Categories(id), name TEXT NOT NULL, pack TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', image TEXT, price INTEGER NOT NULL CHECK(price>0), available INTEGER NOT NULL DEFAULT 1 CHECK(available IN (0,1)))");
        db.execSQL("CREATE TABLE Cart(user_id INTEGER NOT NULL REFERENCES Users(id), product_id INTEGER NOT NULL REFERENCES Products(id), quantity INTEGER NOT NULL CHECK(quantity>0), PRIMARY KEY(user_id,product_id))");
        db.execSQL("CREATE TABLE Orders(id INTEGER PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES Users(id), created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, status INTEGER NOT NULL DEFAULT 0 CHECK(status BETWEEN 0 AND 3))");
        db.execSQL("CREATE TABLE OrderItems(id INTEGER PRIMARY KEY, order_id INTEGER NOT NULL REFERENCES Orders(id), product_id INTEGER REFERENCES Products(id) ON DELETE SET NULL, name TEXT NOT NULL, pack TEXT NOT NULL, quantity INTEGER NOT NULL CHECK(quantity>0), price INTEGER NOT NULL CHECK(price>0), UNIQUE(order_id,product_id))");
        db.execSQL("INSERT INTO Users(id,login,role) VALUES(1,'guest','guest')");
        for (int label : new int[]{R.string.fruit, R.string.dairy, R.string.bread}) {
            db.execSQL("INSERT INTO Categories(name) VALUES(?)", new Object[]{context.getString(label)});
        }
        seed(db, R.string.apple, 1, 500, 11900);
        seed(db, R.string.banana, 1, 500, 8900);
        seed(db, R.string.milk, 2, 0, 9000);
        seed(db, R.string.loaf, 3, 400, 5000);
        seed(db, R.string.cheese, 2, 200, 18900);
        seed(db, R.string.croissant, 3, 80, 7900);
    }

    private void seed(SQLiteDatabase db, int name, int category, int grams, int price) {
        String pack = grams == 0 ? context.getString(R.string.liter) : context.getString(R.string.grams, grams);
        db.execSQL("INSERT INTO Products(name,category_id,pack,price) VALUES(?,?,?,?)",
                new Object[]{context.getString(name), category, pack, price});
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion != 1 || newVersion != 2) throw new IllegalStateException("Missing migration");
        db.execSQL("ALTER TABLE OrderItems RENAME TO OldItems");
        db.execSQL("CREATE TABLE OrderItems(id INTEGER PRIMARY KEY, order_id INTEGER NOT NULL REFERENCES Orders(id), product_id INTEGER REFERENCES Products(id) ON DELETE SET NULL, name TEXT NOT NULL, pack TEXT NOT NULL, quantity INTEGER NOT NULL CHECK(quantity>0), price INTEGER NOT NULL CHECK(price>0), UNIQUE(order_id,product_id))");
        db.execSQL("INSERT INTO OrderItems(order_id,product_id,name,pack,quantity,price) SELECT i.order_id,i.product_id,p.name,p.pack,i.quantity,i.price FROM OldItems i JOIN Products p ON p.id=i.product_id");
        db.execSQL("DROP TABLE OldItems");
    }
}
