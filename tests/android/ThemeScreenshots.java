package ke.kigo.rill;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Emulator-only harness. Copied into a disposable build, never included in the normal APK. */
public final class ThemeScreenshots extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            var prefs = context.getSharedPreferences(SavingPlan.PREFS, 0);
            long start = LocalDate.now(ZoneId.of("Africa/Nairobi")).withDayOfMonth(1)
                    .atStartOfDay(ZoneId.of("Africa/Nairobi")).toInstant().toEpochMilli();
            prefs.edit().putBoolean("secure", false).putLong("start", start).putInt("batch", 500)
                    .putInt("value", 10).putInt("cap", 50).putString("categorizedFor", "0.10.0").commit();
            Updater.setAutomatic(context, false);
            Ledger ledger = Ledger.open(context);
            long now = System.currentTimeMillis();
            ledger.add(List.of(
                    new Entry("Cash", "DEMO-01", now-60000, "Corner Cafe", 65000, 0, "expense", "Dining"),
                    new Entry("M-PESA", "DEMO-02", now-3600000, "Fresh Market", 184000, 0, "expense", "Groceries"),
                    new Entry("Cash", "DEMO-03", now-7200000, "Bus fare", 10000, 0, "expense", "Transport"),
                    new Entry("M-PESA", "DEMO-04", now-86400000, "Internet", 250000, 0, "expense", "Bills"),
                    new Entry("Cash", "DEMO-05", now-172800000, "Bookshop", 120000, 0, "expense", "Shopping"),
                    new Entry("Cash", "DEMO-06", now-259200000, "Studio project", 6000000, 0, "income", "Other")));
            ledger.saveBudget(Budgets.cycle(context).at(Budgets.today()).start().toEpochDay(),
                    Map.of("Dining", 600000L, "Groceries", 1500000L, "Transport", 500000L, "Bills", 800000L));
            for (String mode : new String[]{"light", "dark"}) {
                prefs.edit().putString("appearance", mode).commit();
                Activity activity = startActivitySync(new Intent(context, MainActivity.class)
                        .setAction("ke.kigo.rill.THEME_TEST").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                SystemClock.sleep(2000);
                if (Palette.of(context).dark() != mode.equals("dark")) throw new AssertionError("Wrong palette");
                int[] tabs = {0, 2, 3, 1, 4};
                String[] names = {"home", "analytics", "savings", "budget", "settings"};
                for (int i = 0; i < tabs.length; i++) {
                    int tab = tabs[i];
                    runOnMainSync(() -> {
                        try {
                            Field field = MainActivity.class.getDeclaredField("tab"); field.setAccessible(true); field.setInt(activity, tab);
                            Method render = MainActivity.class.getDeclaredMethod("render", boolean.class); render.setAccessible(true); render.invoke(activity, false);
                        } catch (Exception e) { throw new RuntimeException(e); }
                    });
                    SystemClock.sleep(1200);
                    capture(context, mode + "-" + names[i]);
                }
                runOnMainSync(() -> {
                    try {
                        Method appearance = MainActivity.class.getDeclaredMethod("appearancePage");
                        appearance.setAccessible(true); appearance.invoke(activity);
                    } catch (Exception e) { throw new RuntimeException(e); }
                });
                SystemClock.sleep(600);
                capture(context, mode + "-appearance");
                runOnMainSync(activity::finish);
                SystemClock.sleep(600);
            }
            result.putString("stream", "Theme screenshots captured from Android emulator with synthetic data.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("stream", android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void capture(Context context, String name) throws Exception {
        getUiAutomation().waitForIdle(500, 5000);
        Bitmap image = getUiAutomation().takeScreenshot();
        if (image == null) throw new AssertionError("No screenshot: " + name);
        try (var output = new FileOutputStream(new File(context.getFilesDir(), name + ".png"))) {
            image.compress(Bitmap.CompressFormat.PNG, 100, output);
        }
        image.recycle();
    }
}
