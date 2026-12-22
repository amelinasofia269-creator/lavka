package ru.college.lavka;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.tabs.TabLayout;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private ShopRepository repository;
    private ShopRepository.Catalog catalog = new ShopRepository.Catalog();
    private Accounts accounts;
    private Accounts.User user;
    private final List<ShopRepository.Product> visible = new ArrayList<>();
    private final ProductAdapter adapter = new ProductAdapter();
    private TabLayout tabs;
    private TextView total;
    private boolean cart;
    private int category;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.store_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        if (state != null) {
            category = state.getInt("category");
            cart = state.getBoolean("cart");
        }
        repository = new ShopRepository(this);
        accounts = new Accounts(this);
        findViewById(R.id.root).setVisibility(View.INVISIBLE);
        findViewById(R.id.logout).setOnClickListener(v -> {
            v.setEnabled(false);
            ShopRepository.worker.execute(() -> {
                accounts.logout();
                runOnUiThread(this::returnToLogin);
            });
        });
        ShopRepository.worker.execute(() -> {
            try {
                Accounts.User session = accounts.current();
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (session == null) {
                        returnToLogin();
                        return;
                    }
                    user = session;
                    ((TextView)findViewById(R.id.account)).setText(getString(
                            user.admin ? R.string.admin : R.string.pickup, user.login));
                    if (user.admin) {
                        if (cart) showSection(false);
                        findViewById(R.id.navigation).setVisibility(View.GONE);
                        total.setVisibility(View.GONE);
                    }
                    findViewById(R.id.root).setVisibility(View.VISIBLE);
                    loadCatalog(0, 0);
                });
            } catch (android.database.SQLException e) {
                runOnUiThread(this::returnToLogin);
            }
        });
        BottomNavigationView nav = findViewById(R.id.navigation);
        showSection(cart);
        nav.setSelectedItemId(cart ? R.id.cart : R.id.catalog);
        nav.setOnItemSelectedListener(item -> {
            boolean next = item.getItemId() == R.id.cart;
            if (next != cart) showSection(next);
            return true;
        });
    }

    private void showSection(boolean basket) {
        if (getSupportFragmentManager().isStateSaved()) return;
        cart = basket;
        ShopSection section = (ShopSection) getSupportFragmentManager().findFragmentById(R.id.section);
        if (section == null || (section instanceof CartFragment) != cart) {
            if (tabs != null) ((RecyclerView)findViewById(R.id.products)).setAdapter(null);
            section = cart ? new CartFragment() : new CatalogFragment();
            getSupportFragmentManager().beginTransaction().replace(R.id.section, section).commitNow();
        }
        currentSection = section;
        total = findViewById(R.id.total);
        RecyclerView list = findViewById(R.id.products);
        int width = getResources().getConfiguration().screenWidthDp;
        list.setLayoutManager(new GridLayoutManager(this, width < 300 ? 1 : width >= 600 ? 3 : 2));
        list.setNestedScrollingEnabled(false);
        list.setAdapter(adapter);
        tabs = findViewById(R.id.tabs);
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                category = (int) tab.getTag();
                refresh();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        BottomNavigationView nav = findViewById(R.id.navigation);
        findViewById(R.id.history).setOnClickListener(v -> openOrders());
        findViewById(R.id.categories).setOnClickListener(v -> manageCategories());
        findViewById(R.id.add_product).setOnClickListener(v -> {
            if (catalog.categories.isEmpty()) {
                notifyUser(R.string.category_first);
                manageCategories();
            } else AdminEditor.showForm(this, catalog, null, category, true);
        });
        findViewById(R.id.review).setOnClickListener(v -> {
            if (visible.isEmpty()) nav.setSelectedItemId(R.id.catalog);
            else reviewOrder();
        });
        populateTabs();
        refresh();
    }

    private ShopSection currentSection;

    private void populateTabs() {
        tabs.removeAllTabs();
        tabs.addTab(tabs.newTab().setText(R.string.all).setTag(0), false);
        TabLayout.Tab selected = tabs.getTabAt(0);
        for (java.util.Map.Entry<Integer,String> entry : catalog.categories.entrySet()) {
            TabLayout.Tab tab = tabs.newTab().setText(entry.getValue()).setTag(entry.getKey());
            tabs.addTab(tab, false);
            if (entry.getKey() == category) selected = tab;
        }
        if (catalog.categories.isEmpty() && category != 0) return;
        tabs.selectTab(selected);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("category", category);
        state.putBoolean("cart", cart);
    }

    private void returnToLogin() {
        if (isFinishing() || isDestroyed()) return;
        startActivity(new android.content.Intent(this, AuthActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void loadCatalog(int product, int delta) {
        updateCatalog(() -> {
            if (delta != 0) repository.change(user.id, product, delta);
        });
    }

    private void updateCatalog(Runnable action) {
        ShopRepository.worker.execute(() -> {
            try {
                action.run();
                ShopRepository.Catalog result = repository.read(user);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    boolean rebuild = !catalog.categories.equals(result.categories);
                    catalog = result;
                    if (rebuild || tabs.getTabCount() == 0) populateTabs();
                    refresh();
                });
            } catch (SecurityException expired) {
                runOnUiThread(this::returnToLogin);
            } catch (android.database.SQLException error) {
                android.util.Log.e("Lavka", "Database error", error);
                notifyUser(user.admin ? R.string.admin_failed : R.string.db_error);
            }
        });
    }

    @Override protected void onDestroy() {
        ShopRepository.worker.execute(accounts::close);
        ShopRepository.worker.execute(repository::close);
        super.onDestroy();
    }

    static String money(long amount) {
        return amount % 100 == 0 ? Long.toString(amount / 100)
                : String.format(java.util.Locale.ROOT, "%d,%02d", amount / 100, amount % 100);
    }

    private void openOrders() {
        startActivity(new android.content.Intent(this, OrdersActivity.class));
    }

    private void checkout(List<ShopRepository.Product> confirmed) {
        View review = findViewById(R.id.review);
        review.setEnabled(false);
        ShopRepository.worker.execute(() -> {
            try {
                long id = repository.checkout(user.id, confirmed);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    review.setEnabled(true);
                    loadCatalog(0, 0);
                    String message = id == 0 ? getString(R.string.cart_changed) : getString(R.string.placed, id);
                    android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
                    if (id > 0) openOrders();
                });
            } catch (SecurityException expired) {
                runOnUiThread(this::returnToLogin);
            } catch (android.database.SQLException error) {
                runOnUiThread(() -> {
                    review.setEnabled(true);
                    android.widget.Toast.makeText(this, R.string.checkout_failed, android.widget.Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void reviewOrder() {
        List<ShopRepository.Product> confirmed = new ArrayList<>(visible);
        StringBuilder lines = new StringBuilder();
        for (ShopRepository.Product p : visible) {
            lines.append(getString(R.string.order_line, p.name, p.count, money(p.price * p.count))).append("\n");
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.order_pickup).setMessage(lines.append("\n").append(total.getText()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.confirm_order, (d, which) -> checkout(confirmed)).show();
    }

    private void refresh() {
        tabs.setVisibility(cart ? View.GONE : View.VISIBLE);
        boolean admin = user != null && user.admin;
        findViewById(R.id.admin_tools).setVisibility(admin ? View.VISIBLE : View.GONE);
        findViewById(R.id.order_bar).setVisibility(cart || admin ? View.VISIBLE : View.GONE);
        ((TextView)findViewById(R.id.cart_heading)).setText(admin ? R.string.catalog : R.string.cart);
        ((TextView)findViewById(R.id.history)).setText(admin ? R.string.all_orders : R.string.my_orders);
        View banner = findViewById(R.id.banner);
        banner.setVisibility(View.GONE);
        visible.clear();
        long sum = 0;
        for (ShopRepository.Product product : catalog.products) {
            if (!cart && product.available && product.name.equals(getString(R.string.apple))) {
                banner.setVisibility(View.VISIBLE);
                banner.setClipToOutline(true);
                ((TextView)findViewById(R.id.deal)).setText(getString(R.string.apple_deal, money(product.price)));
            }
            sum += product.count * product.price;
            if (currentSection.includes(product, category)) visible.add(product);
        }
        total.setVisibility(cart ? View.VISIBLE : View.GONE);
        total.setText(sum == 0 ? getString(R.string.empty) : getString(R.string.order_sum, money(sum)));
        TextView review = findViewById(R.id.review);
        review.setVisibility(cart ? View.VISIBLE : View.GONE);
        review.setText(sum == 0 ? R.string.choose_goods : R.string.review_order);
        BottomNavigationView nav = findViewById(R.id.navigation);
        nav.getMenu().findItem(R.id.cart).setTitle(sum == 0 ? getString(R.string.cart) : getString(R.string.cart_sum, money(sum)));
        adapter.notifyDataSetChanged();
    }

    private void notifyUser(int message) {
        runOnUiThread(() -> android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show());
    }

    private void manageCategories() {
        ShopRepository.Catalog snapshot = catalog;
        List<Integer> ids = new ArrayList<>(snapshot.categories.keySet());
        List<String> labels = new ArrayList<>(snapshot.categories.values());
        labels.add(0, getString(R.string.new_category));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.categories)
                .setItems(labels.toArray(new String[0]), (dialog, i) ->
                        AdminEditor.showForm(this, snapshot, null, i == 0 ? 0 : ids.get(i - 1), false))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private boolean canEdit() {
        if (user != null && user.admin) return true;
        notifyUser(R.string.admin_failed);
        return false;
    }

    void saveProduct(int id, int target, String name, String pack, long price, String description, boolean available) {
        if (!canEdit()) return;
        if (category != 0 && category != target) tabs.selectTab(tabs.getTabAt(0));
        updateCatalog(() -> {
            repository.saveProduct(user.id, id, target, name, pack, price, description, available);
            notifyUser(R.string.admin_done);
        });
    }

    void saveCategory(int id, String name) {
        if (!canEdit()) return;
        updateCatalog(() -> {
            repository.saveCategory(user.id, id, name);
            notifyUser(R.string.admin_done);
        });
    }

    void removeEntry(boolean product, int id) {
        if (!canEdit()) return;
        updateCatalog(() -> {
            if (product) repository.deleteProduct(user.id, id);
            else if (!repository.deleteCategory(user.id, id)) {
                notifyUser(R.string.occupied);
                return;
            }
            notifyUser(R.string.admin_done);
        });
    }

    private static class Row extends RecyclerView.ViewHolder {
        final TextView name, price, count;
        final View plus, minus;

        Row(View view) {
            super(view);
            name = view.findViewById(R.id.name);
            price = view.findViewById(R.id.price);
            count = view.findViewById(R.id.count);
            plus = view.findViewById(R.id.plus);
            minus = view.findViewById(R.id.minus);
        }
    }

    private class ProductAdapter extends RecyclerView.Adapter<Row> {
        @Override public int getItemCount() { return visible.size(); }

        @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
            return new Row(getLayoutInflater().inflate(R.layout.store_tile, parent, false));
        }

        @Override public void onBindViewHolder(Row row, int position) {
            ShopRepository.Product product = visible.get(position);
            int split = product.name.indexOf(' ');
            boolean hasEmoji = split > 0 && Character.getType(product.name.codePointAt(0)) == Character.OTHER_SYMBOL;
            String name = hasEmoji ? product.name.substring(split + 1) : product.name;
            TextView emoji = row.itemView.findViewById(R.id.emoji);
            emoji.setText(hasEmoji ? product.name.substring(0, split) : getString(R.string.fallback_emoji));
            emoji.setBackgroundResource(position % 3 == 0 ? R.drawable.fresh :
                    position % 3 == 1 ? R.drawable.warm : R.drawable.cool);
            row.name.setText(name);
            row.price.setText(getString(R.string.price, product.pack, money(product.price)));
            row.itemView.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                    .setTitle(product.name)
                    .setMessage(getString(R.string.product_info, catalog.categories.get(product.category),
                            row.price.getText()) + (product.description.isEmpty() ? "" : "\n\n" + product.description))
                    .setPositiveButton(android.R.string.ok, null).show());
            if (user.admin) {
                if (!product.available) row.price.setText(getString(R.string.unavailable, row.price.getText()));
                row.count.setVisibility(View.GONE);
                row.plus.setVisibility(View.GONE);
                row.minus.setVisibility(View.GONE);
                View edit = row.itemView.findViewById(R.id.edit_price);
                edit.setVisibility(View.VISIBLE);
                edit.setOnClickListener(v -> AdminEditor.showForm(MainActivity.this, catalog, product, product.category, true));
                return;
            }
            row.count.setText(product.count > 0 ? String.valueOf(product.count) : getString(R.string.cost, money(product.price)));
            row.count.setGravity(product.count > 0 ? android.view.Gravity.CENTER : android.view.Gravity.START);
            row.minus.setVisibility(product.count > 0 ? View.VISIBLE : View.GONE);
            row.plus.setContentDescription(getString(R.string.add, name));
            row.minus.setContentDescription(getString(R.string.remove, name));
            row.minus.setOnClickListener(v -> loadCatalog(product.id, -1));
            row.plus.setOnClickListener(v -> loadCatalog(product.id, 1));
        }
    }
}
