package ru.college.lavka;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class ProductActivity extends AppCompatActivity {
    static final String EXTRA_ID = "product_id";
    private Accounts accounts;
    private ShopRepository repo;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.product_details);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.detail_root), (view, insets) -> {
            androidx.core.graphics.Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        findViewById(R.id.back).setOnClickListener(v -> finish());
        accounts = new Accounts(this);
        repo = new ShopRepository(this);
        int id = getIntent().getIntExtra(EXTRA_ID, -1);
        ShopRepository.worker.execute(() -> {
            try {
                Accounts.User user = accounts.current();
                if (user != null) {
                    ShopRepository.Catalog catalog = repo.read(user);
                    for (ShopRepository.Product item : catalog.products) {
                        if (item.id == id) {
                            runOnUiThread(() -> render(user, item, catalog.categories.get(item.category)));
                            return;
                        }
                    }
                }
                runOnUiThread(this::finish);
            } catch (SecurityException | android.database.SQLException e) {
                fail();
            }
        });
    }

    private void render(Accounts.User user, ShopRepository.Product item, String category) {
        if (isDestroyed() || isFinishing()) return;
        int space = item.name.indexOf(' ');
        boolean icon = space > 0 && Character.getType(item.name.codePointAt(0)) == Character.OTHER_SYMBOL;
        ((TextView)findViewById(R.id.emoji)).setText(icon ? item.name.substring(0, space) : getString(R.string.fallback_emoji));
        ((TextView)findViewById(R.id.name)).setText(icon ? item.name.substring(space + 1) : item.name);
        String price = getString(R.string.cost, MainActivity.money(item.price));
        ((TextView)findViewById(R.id.price)).setText(item.available ? price : getString(R.string.unavailable, price));
        String info = getString(R.string.detail_info, category, item.pack);
        ((TextView)findViewById(R.id.details)).setText(item.description.isEmpty() ? info : info + "\n\n" + item.description);
        if (user.admin || !item.available) return;
        View button = findViewById(R.id.add_one);
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(v -> {
            v.setEnabled(false);
            ShopRepository.worker.execute(() -> {
                try {
                    repo.change(user.id, item.id, 1);
                    runOnUiThread(() -> {
                        if (isDestroyed() || isFinishing()) return;
                        Toast.makeText(this, R.string.added_one, Toast.LENGTH_SHORT).show();
                        setResult(RESULT_OK);
                        finish();
                    });
                } catch (SecurityException | android.database.SQLException e) { fail(); }
            });
        });
    }

    private void fail() {
        runOnUiThread(() -> {
            Toast.makeText(this, R.string.db_error, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    @Override protected void onDestroy() {
        ShopRepository.worker.execute(accounts::close);
        ShopRepository.worker.execute(repo::close);
        super.onDestroy();
    }
}
