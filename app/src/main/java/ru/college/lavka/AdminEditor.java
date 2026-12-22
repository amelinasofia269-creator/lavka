package ru.college.lavka;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import java.util.ArrayList;

public class AdminEditor extends DialogFragment {
    private EditText name, pack, cost, description;
    private CheckBox stock;
    private Spinner spinner;
    private boolean product;
    private int id;

    static void showForm(MainActivity host, ShopRepository.Catalog catalog, ShopRepository.Product item,
                         int category, boolean product) {
        Bundle b = new Bundle();
        b.putBoolean("product", product);
        b.putInt("id", product ? (item == null ? 0 : item.id) : category);
        b.putInt("category", item == null ? category : item.category);
        b.putIntegerArrayList("keys", new ArrayList<>(catalog.categories.keySet()));
        b.putStringArrayList("labels", new ArrayList<>(catalog.categories.values()));
        if (item != null) {
            b.putString("name", item.name);
            b.putString("pack", item.pack);
            b.putString("cost", MainActivity.money(item.price));
            b.putString("description", item.description);
            b.putBoolean("available", item.available);
        } else if (!product) b.putString("name", catalog.categories.get(category));
        AdminEditor editor = new AdminEditor();
        editor.setArguments(b);
        editor.show(host.getSupportFragmentManager(), "editor");
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        Bundle b = requireArguments();
        id = b.getInt("id");
        product = b.getBoolean("product");
        View form = getLayoutInflater().inflate(R.layout.admin_form, null);
        form.findViewById(R.id.product_fields).setVisibility(product ? View.VISIBLE : View.GONE);
        form.findViewById(R.id.category_name).setVisibility(product ? View.GONE : View.VISIBLE);
        name = form.findViewById(product ? R.id.item_name : R.id.category_name);
        name.setText(b.getString("name", ""));
        if (product) {
            pack = form.findViewById(R.id.item_pack);
            cost = form.findViewById(R.id.item_cost);
            description = form.findViewById(R.id.item_description);
            stock = form.findViewById(R.id.in_stock);
            spinner = form.findViewById(R.id.category_spinner);
            pack.setText(b.getString("pack", ""));
            cost.setText(b.getString("cost", "").replace(',', '.'));
            description.setText(b.getString("description", ""));
            stock.setChecked(b.getBoolean("available", true));
            spinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item,
                    b.getStringArrayList("labels")));
            spinner.setSelection(Math.max(0, b.getIntegerArrayList("keys").indexOf(b.getInt("category"))));
        }
        View remove = form.findViewById(R.id.remove_entry);
        remove.setVisibility(id == 0 ? View.GONE : View.VISIBLE);
        remove.setOnClickListener(v -> {
            AlertDialog.Builder confirm = new AlertDialog.Builder(requireContext())
                    .setTitle(getString(R.string.remove_question, b.getString("name")))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.remove_item, (d, which) -> {
                        ((MainActivity)requireActivity()).removeEntry(product, id);
                        dismiss();
                    });
            if (product) confirm.setMessage(R.string.remove_warning);
            confirm.show();
        });
        int title = product ? (id == 0 ? R.string.new_product : R.string.edit_product)
                : (id == 0 ? R.string.new_category : R.string.edit_category);
        AlertDialog dialog = new AlertDialog.Builder(requireContext()).setTitle(title).setView(form)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.save, null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save()));
        return dialog;
    }

    private void save() {
        MainActivity host = (MainActivity) requireActivity();
        String title = name.getText().toString().trim();
        if (title.isEmpty()) { name.setError(getString(R.string.required)); return; }
        Bundle b = requireArguments();
        ArrayList<Integer> keys = b.getIntegerArrayList("keys");
        if (!product) {
            if (title.equalsIgnoreCase(getString(R.string.all))) {
                name.setError(getString(R.string.reserved_category));
                return;
            }
            ArrayList<String> labels = b.getStringArrayList("labels");
            for (int i = 0; i < labels.size(); i++) {
                if (keys.get(i) != id && title.equalsIgnoreCase(labels.get(i))) {
                    name.setError(getString(R.string.duplicate_category));
                    return;
                }
            }
            host.saveCategory(id, title);
        } else {
            String size = pack.getText().toString().trim();
            if (size.isEmpty()) { pack.setError(getString(R.string.required)); return; }
            String value = cost.getText().toString().trim().replace(',', '.');
            if (!value.matches("[0-9]{1,6}([.][0-9]{1,2})?") || new java.math.BigDecimal(value).signum() <= 0) {
                cost.setError(getString(R.string.bad_price));
                return;
            }
            long price = new java.math.BigDecimal(value).movePointRight(2).longValueExact();
            host.saveProduct(id, keys.get(spinner.getSelectedItemPosition()), title, size, price,
                    description.getText().toString().trim(), stock.isChecked());
        }
        dismiss();
    }
}
