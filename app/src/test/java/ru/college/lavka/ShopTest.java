package ru.college.lavka;

import android.content.Context;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteConstraintException;
import android.widget.EditText;
import android.widget.TextView;
import org.robolectric.Robolectric;
import org.robolectric.annotation.LooperMode;
import static org.robolectric.Shadows.shadowOf;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@LooperMode(LooperMode.Mode.PAUSED)
public class ShopTest {
    private static void drain() throws Exception {
        for (int i = 0; i < 4; i++) {
            ShopRepository.worker.submit(() -> {}).get(30, TimeUnit.SECONDS);
            shadowOf(android.os.Looper.getMainLooper()).idle();
        }
    }

    @Test public void authFormValidation() throws Exception {
        try (var controller = Robolectric.buildActivity(AuthActivity.class).setup()) {
            drain();
            AuthActivity screen = controller.get();
            EditText login = screen.findViewById(R.id.login);
            EditText password = screen.findViewById(R.id.password);
            EditText repeat = screen.findViewById(R.id.repeat);
            screen.findViewById(R.id.submit).performClick();
            assertNotNull(login.getError());
            assertNotNull(password.getError());
            login.setText("admin");
            password.setText("123");
            screen.findViewById(R.id.submit).performClick();
            assertNotNull(password.getError());
            password.setText("long-enough");
            repeat.setText("different");
            screen.findViewById(R.id.submit).performClick();
            assertNotNull(repeat.getError());
            controller.recreate();
            drain();
            assertEquals("admin", ((EditText)controller.get().findViewById(R.id.login)).getText().toString());
        }
        drain();
    }

    @Test @Config(qualifiers = "land-night")
    public void darkLandscapeCart() throws Exception {
        Accounts accounts = new Accounts(RuntimeEnvironment.getApplication());
        accounts.register("owner", "password", true);
        accounts.register("buyer", "password", false);
        accounts.close();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            drain();
            MainActivity screen = controller.get();
            Configuration config = screen.getResources().getConfiguration();
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, config.orientation);
            assertEquals(Configuration.UI_MODE_NIGHT_YES, config.uiMode & Configuration.UI_MODE_NIGHT_MASK);
            assertEquals(0xff11241c, screen.getColor(R.color.paper));
            com.google.android.material.tabs.TabLayout tabs = screen.findViewById(R.id.tabs);
            tabs.selectTab(tabs.getTabAt(2));
            controller.recreate();
            drain();
            screen = controller.get();
            tabs = screen.findViewById(R.id.tabs);
            assertEquals(2, tabs.getSelectedTabPosition());
            com.google.android.material.bottomnavigation.BottomNavigationView nav = screen.findViewById(R.id.navigation);
            nav.setSelectedItemId(R.id.cart);
            assertTrue(screen.getSupportFragmentManager().findFragmentById(R.id.section) instanceof CartFragment);
            assertEquals(screen.getString(R.string.empty), ((TextView)screen.findViewById(R.id.total)).getText().toString());
            nav.setSelectedItemId(R.id.catalog);
            assertTrue(screen.getSupportFragmentManager().findFragmentById(R.id.section) instanceof CatalogFragment);
            assertEquals(2, ((com.google.android.material.tabs.TabLayout)screen.findViewById(R.id.tabs)).getSelectedTabPosition());
        }
        drain();
    }

    @Test public void fullOrderFlow() {
        Context context = RuntimeEnvironment.getApplication();
        Accounts accounts = new Accounts(context);
        ShopRepository repo = new ShopRepository(context);
        accounts.register("owner", "password", true);
        Accounts.User admin = accounts.current();
        assertThrows(IllegalStateException.class, () -> accounts.register("other", "password", true));
        accounts.logout();
        assertNull(accounts.current());
        assertFalse(accounts.login("owner", "wrong"));
        accounts.register("Ирина", "password", false);
        Accounts.User buyer = accounts.current();
        assertThrows(SQLiteConstraintException.class, () -> accounts.register("ИРИНА", "password", false));
        assertThrows(SecurityException.class, () -> repo.deleteProduct(buyer.id, 3));
        assertThrows(SecurityException.class, () -> repo.saveCategory(admin.id, 0, "New"));
        assertEquals(0, repo.checkout(buyer.id, new ArrayList<>()));
        repo.change(buyer.id, 3, 1);
        repo.change(buyer.id, 3, 1);
        repo.change(buyer.id, 4, 1);
        List<ShopRepository.Product> items = repo.read(buyer).products.subList(2, 4);
        assertEquals(23000, items.get(0).price * items.get(0).count + items.get(1).price);
        repo.change(buyer.id, 3, -1);
        assertEquals(0, repo.checkout(buyer.id, items));
        items = repo.read(buyer).products.subList(2, 4);
        assertTrue(repo.checkout(buyer.id, items) > 0);
        assertEquals(0, repo.checkout(buyer.id, items));
        assertEquals(0, repo.read(buyer).products.get(2).count);
        ShopRepository.Order order = repo.orders(buyer).get(0);
        assertEquals(14000, order.total);
        assertThrows(SecurityException.class, () -> repo.advance(buyer.id, order));
        accounts.register("second", "password", false);
        assertTrue(repo.orders(accounts.current()).isEmpty());
        assertTrue(accounts.login("owner", "password"));
        for (int stage = 0; stage < 3; stage++) {
            ShopRepository.Order current = repo.orders(admin).get(0);
            repo.advance(admin.id, current);
            repo.advance(admin.id, current);
            assertEquals(stage + 1, repo.orders(admin).get(0).status);
        }
        repo.deleteProduct(admin.id, 3);
        assertTrue(accounts.login("ИРИНА", "password"));
        assertEquals(14000, repo.orders(buyer).get(0).total);
        assertEquals(3, repo.orders(buyer).get(0).status);
        repo.close();
        accounts.close();
    }
    @Test @Config(qualifiers = "port-notnight")
    public void adminFormRotation() throws Exception {
        Accounts accounts = new Accounts(RuntimeEnvironment.getApplication());
        accounts.register("owner", "password", true);
        accounts.close();
        try (var controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            drain();
            MainActivity screen = controller.get();
            assertEquals(0xffffffff, screen.getColor(R.color.paper));
            screen.findViewById(R.id.add_product).performClick();
            drain();
            AdminEditor form = (AdminEditor) screen.getSupportFragmentManager().findFragmentByTag("editor");
            EditText title = form.requireDialog().findViewById(R.id.item_name);
            title.setText("Апельсины");
            RuntimeEnvironment.setQualifiers("+land");
            controller.configurationChange();
            drain();
            screen = controller.get();
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, screen.getResources().getConfiguration().orientation);
            form = (AdminEditor) screen.getSupportFragmentManager().findFragmentByTag("editor");
            title = form.requireDialog().findViewById(R.id.item_name);
            assertEquals("Апельсины", title.getText().toString());
            EditText pack = form.requireDialog().findViewById(R.id.item_pack);
            EditText price = form.requireDialog().findViewById(R.id.item_cost);
            pack.setText("1 кг");
            price.setText("0");
            androidx.appcompat.app.AlertDialog dialog = (androidx.appcompat.app.AlertDialog) form.requireDialog();
            dialog.getButton(-1).performClick();
            assertNotNull(price.getError());
            price.setText("120.50");
            dialog.getButton(-1).performClick();
            drain();
            ShopRepository repo = new ShopRepository(screen);
            Accounts restored = new Accounts(screen);
            List<ShopRepository.Product> items = repo.read(restored.current()).products;
            assertEquals(7, items.size());
            assertEquals(12050, items.get(6).price);
            repo.close();
            restored.close();
        }
        drain();
    }

    @Test public void addFromProductScreen() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        Accounts accounts = new Accounts(context);
        accounts.register("owner", "password", true);
        accounts.register("buyer", "password", false);
        android.content.Intent intent = new android.content.Intent(context, ProductActivity.class)
                .putExtra(ProductActivity.EXTRA_ID, 3);
        try (var controller = Robolectric.buildActivity(ProductActivity.class, intent).setup()) {
            drain();
            assertTrue(((TextView)controller.get().findViewById(R.id.price)).getText().toString().contains("90"));
            controller.get().findViewById(R.id.add_one).performClick();
            drain();
            ShopRepository repo = new ShopRepository(context);
            assertEquals(1, repo.read(accounts.current()).products.get(2).count);
            repo.close();
        }
        accounts.close();
        drain();
    }

    @Test public void initialCatalog() {
        Context context = RuntimeEnvironment.getApplication();
        Accounts accounts = new Accounts(context);
        assertTrue(accounts.needsSetup());
        accounts.register("owner", "secret123", true);
        ShopRepository repo = new ShopRepository(context);
        assertEquals(6, repo.read(accounts.current()).products.size());
        repo.close();
        accounts.close();
    }
}
