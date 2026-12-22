package ru.college.lavka;

import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class AuthActivity extends AppCompatActivity {
    private Accounts accounts;
    private EditText login, password, repeat;
    private Button submit, toggle;
    private boolean setup, register;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_auth);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.auth_root), (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        accounts = new Accounts(this);
        login = findViewById(R.id.login);
        password = findViewById(R.id.password);
        repeat = findViewById(R.id.repeat);
        submit = findViewById(R.id.submit);
        toggle = findViewById(R.id.switch_mode);
        register = state != null && state.getBoolean("register");
        toggle.setOnClickListener(v -> {
            register = !register;
            password.setText("");
            repeat.setText("");
            login.setError(null);
            render();
        });
        submit.setOnClickListener(v -> authenticate());
        ShopRepository.worker.execute(() -> {
            try {
                boolean signedIn = accounts.current() != null;
                boolean initial = accounts.needsSetup();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (signedIn) openShop();
                    else {
                        setup = initial;
                        render();
                    }
                });
            } catch (RuntimeException e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.auth_error, Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        });
    }

    private void render() {
        findViewById(R.id.form).setVisibility(View.VISIBLE);
        ((TextView)findViewById(R.id.heading)).setText(setup ? R.string.setup_info :
                register ? R.string.registration : R.string.sign_in);
        repeat.setVisibility(setup || register ? View.VISIBLE : View.GONE);
        submit.setText(setup ? R.string.create_admin : register ? R.string.sign_up : R.string.sign_in);
        toggle.setVisibility(setup ? View.GONE : View.VISIBLE);
        toggle.setText(register ? R.string.to_login : R.string.to_register);
    }

    private void authenticate() {
        String name = login.getText().toString().trim();
        String secret = password.getText().toString();
        boolean creating = setup || register;
        if (name.isEmpty()) login.setError(getString(R.string.required));
        if (secret.trim().isEmpty()) password.setError(getString(R.string.required));
        if (name.isEmpty() || secret.trim().isEmpty()) return;
        if (!name.matches("[а-яА-ЯёЁa-zA-Z0-9._-]{3,32}")) {
            login.setError(getString(R.string.bad_login));
            return;
        }
        if (creating && secret.trim().length() < 8) {
            password.setError(getString(R.string.bad_password));
            return;
        }
        if (creating && !secret.equals(repeat.getText().toString())) {
            repeat.setError(getString(R.string.mismatch));
            return;
        }
        setBusy(true);
        ShopRepository.worker.execute(() -> {
            try {
                if (creating) accounts.register(name, secret, setup);
                else if (!accounts.login(name, secret)) {
                    error(R.string.invalid);
                    return;
                }
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (creating) Toast.makeText(this, R.string.success, Toast.LENGTH_SHORT).show();
                    openShop();
                });
            } catch (SQLiteConstraintException duplicate) {
                error(R.string.taken);
            } catch (RuntimeException e) {
                error(R.string.auth_error);
            }
        });
    }

    private void setBusy(boolean busy) {
        for (View view : new View[]{login, password, repeat, submit, toggle}) view.setEnabled(!busy);
        if (busy) submit.setText(R.string.waiting);
        else render();
    }

    private void error(int message) {
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            setBusy(false);
            (message == R.string.taken ? login : password).setError(getString(message));
        });
    }

    private void openShop() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("register", register);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        ShopRepository.worker.execute(accounts::close);
        super.onDestroy();
    }
}
