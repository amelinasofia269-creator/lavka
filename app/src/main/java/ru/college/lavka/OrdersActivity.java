package ru.college.lavka;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import static ru.college.lavka.MainActivity.money;

public class OrdersActivity extends AppCompatActivity {
    private Accounts accounts;
    private ShopRepository repository;
    private final OrderAdapter adapter = new OrderAdapter();
    private boolean admin;
    private String[] statuses, actions;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.orders);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.orders_root), (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        statuses = getResources().getStringArray(R.array.statuses);
        actions = getResources().getStringArray(R.array.actions);
        accounts = new Accounts(this);
        repository = new ShopRepository(this);
        findViewById(R.id.back).setOnClickListener(v -> finish());
        RecyclerView list = findViewById(R.id.orders_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter.setStateRestorationPolicy(RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        list.setAdapter(adapter);
        load(null);
    }

    private void load(ShopRepository.Order advance) {
        ShopRepository.worker.execute(() -> {
            try {
                Accounts.User user = accounts.current();
                if (user == null) throw new SecurityException();
                if (advance != null) repository.advance(user.id, advance);
                List<ShopRepository.Order> result = repository.orders(user);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    admin = user.admin;
                    ((TextView)findViewById(R.id.list_title)).setText(admin ? R.string.all_orders : R.string.my_orders);
                    findViewById(R.id.empty_orders).setVisibility(result.isEmpty() ? View.VISIBLE : View.GONE);
                    adapter.orders = result;
                    adapter.notifyDataSetChanged();
                });
            } catch (SecurityException | android.database.SQLException error) {
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.history_failed, Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        });
    }

    @Override protected void onDestroy() {
        ShopRepository.worker.execute(accounts::close);
        ShopRepository.worker.execute(repository::close);
        super.onDestroy();
    }

    static class Row extends RecyclerView.ViewHolder {
        final TextView title, date, items, amount, next;

        Row(View view) {
            super(view);
            title = view.findViewById(R.id.order_number);
            date = view.findViewById(R.id.order_date);
            items = view.findViewById(R.id.order_items);
            amount = view.findViewById(R.id.order_amount);
            next = view.findViewById(R.id.advance);
        }
    }

    private class OrderAdapter extends RecyclerView.Adapter<Row> {
        List<ShopRepository.Order> orders = new ArrayList<>();

        @Override public int getItemCount() { return orders.size(); }

        @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
            return new Row(getLayoutInflater().inflate(R.layout.order_row, parent, false));
        }

        @Override public void onBindViewHolder(Row row, int position) {
            ShopRepository.Order order = orders.get(position);
            row.title.setText(getString(R.string.order_title, order.id, statuses[order.status]));
            row.date.setText(admin ? getString(R.string.order_owner, order.date, order.login) : order.date);
            StringBuilder lines = new StringBuilder();
            for (ShopRepository.Product item : order.items) {
                if (lines.length() > 0) lines.append("\n\n");
                lines.append(getString(R.string.item_breakdown, item.name, item.pack, item.count,
                        money(item.price), money(item.count * item.price)));
            }
            row.items.setText(lines);
            row.amount.setText(getString(R.string.order_sum, money(order.total)));
            boolean canAdvance = admin && order.status < actions.length;
            row.next.setVisibility(canAdvance ? View.VISIBLE : View.GONE);
            if (canAdvance) {
                row.next.setEnabled(true);
                row.next.setText(actions[order.status]);
                row.next.setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(OrdersActivity.this)
                        .setTitle(getString(R.string.order_title, order.id, statuses[order.status + 1]))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(actions[order.status], (dialog, button) -> {
                            v.setEnabled(false);
                            load(order);
                        }).show());
            }
        }
    }
}
