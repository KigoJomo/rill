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
            String version = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            prefs.edit().putBoolean("secure", false).putLong("start", start).putInt("batch", 500)
                    .putInt("value", 10).putInt("cap", 50).putString("categorizedFor", version).commit();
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
            prefs.edit().remove("appearance").commit();
            if (!Palette.of(context).dark()) throw new AssertionError("Existing default changed");
            for (String category : Categories.NAMES) {
                int color = Palette.LIGHT.tint(category);
                if (contrast(color, Palette.LIGHT.surfaceAlt()) < 4.5) throw new AssertionError("Category contrast: " + category);
            }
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
                    if(tab==2) {
                        runOnMainSync(()-> {
                            try {
                                var demo=new java.util.ArrayList<Entry>(ledger.entries());
                                demo.add(new Entry("Cash","MONTH-FIXTURE",now-400L*86400000,"Demo",100L,0,"expense","Other"));
                                Method picker=MainActivity.class.getDeclaredMethod("pickMonth",List.class);picker.setAccessible(true);picker.invoke(activity,demo);
                            } catch(Exception e) {throw new RuntimeException(e);}
                        });
                        SystemClock.sleep(500);capture(context,mode+"-month-picker");
                        clickDescription("Previous year");SystemClock.sleep(300);
                        java.time.YearMonth chosen=java.time.YearMonth.now(ZoneId.of("Africa/Nairobi")).minusYears(1);
                        clickDescription(chosen.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy",java.util.Locale.ENGLISH)));
                        SystemClock.sleep(600);
                        Field monthField=MainActivity.class.getDeclaredField("monthOffset");monthField.setAccessible(true);
                        if(monthField.getInt(activity)!=12) throw new AssertionError("Month picker selected wrong period");
                        if(ledger.entries().size()!=6) throw new AssertionError("Month picker changed ledger");
                    }
                }
                runOnMainSync(() -> {
                    try {
                        Class<?> route = MainActivity.class.getDeclaredField("setting").getType();
                        Method appearance = MainActivity.class.getDeclaredMethod("openSetting", route);
                        appearance.setAccessible(true); appearance.invoke(activity, route.getField("APPEARANCE").get(null));
                    } catch (Exception e) { throw new RuntimeException(e); }
                });
                SystemClock.sleep(600);
                capture(context, mode + "-appearance");
                for (String page : PAGES) {
                    runOnMainSync(() -> {
                        try {
                            Class<?> route = MainActivity.class.getDeclaredField("setting").getType();
                            Method open = MainActivity.class.getDeclaredMethod("openSetting", route);
                            open.setAccessible(true); open.invoke(activity, route.getField(page.toUpperCase(java.util.Locale.ROOT)).get(null));
                        } catch (Exception e) { throw new RuntimeException(e); }
                    });
                    SystemClock.sleep(600);
                    capture(context, mode + "-" + page);
                }
                runOnMainSync(() -> {
                    try {
                        Class<?> route = MainActivity.class.getDeclaredField("setting").getType();
                        Method open = MainActivity.class.getDeclaredMethod("openSetting", route);
                        open.setAccessible(true); open.invoke(activity, route.getField("APPEARANCE").get(null));
                    } catch (Exception e) { throw new RuntimeException(e); }
                });
                SystemClock.sleep(600);
                if (mode.equals("dark")) {
                    boolean clicked = false;
                    // The page can become visible before accessibility invalidates the old window.
                    // Fetch a fresh tree until the row is actionable; never depend on one cached snapshot.
                    for (int attempt = 0; attempt < 20 && !clicked; attempt++) {
                        var root = getUiAutomation().getRootInActiveWindow();
                        if (root != null) {
                            root.refresh();
                            for (var node : root.findAccessibilityNodeInfosByText("Light")) {
                                if (!"Light".contentEquals(node.getText())) continue;
                                while (node != null && !node.isClickable()) node = node.getParent();
                                if (node != null) clicked = node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
                                if (clicked) break;
                            }
                        }
                        if (!clicked) SystemClock.sleep(250);
                    }
                    if (!clicked) throw new AssertionError("Could not select Light in Appearance");
                    SystemClock.sleep(2000);
                    if (!Palette.mode(context).equals("light")) throw new AssertionError("Theme choice not saved");
                    if (ledger.entries().size() != 6) throw new AssertionError("Theme switch altered ledger");
                    capture(context, "light-switched");
                }
                runOnMainSync(activity::finish);
                SystemClock.sleep(600);
            }
            prefs.edit().putString("appearance", "system").commit();
            for (boolean night : new boolean[]{false, true}) {
                var config = new android.content.res.Configuration(context.getResources().getConfiguration());
                config.uiMode = (config.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        | (night ? android.content.res.Configuration.UI_MODE_NIGHT_YES : android.content.res.Configuration.UI_MODE_NIGHT_NO);
                if (Palette.of(context.createConfigurationContext(config)).dark() != night)
                    throw new AssertionError("System appearance did not follow configuration");
            }
            result.putString("stream", "Theme screenshots captured from Android emulator with synthetic data.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("stream", android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    /** Settings pages captured in both themes, by their Setting name. */
    private static final String[] PAGES = {"payments", "privacy", "banking", "supported", "categories", "data", "updates", "about"};

    private void clickDescription(String description) {
        for(int attempt=0;attempt<20;attempt++) {
            var root=getUiAutomation().getRootInActiveWindow();
            if(root!=null && clickNode(root,description)) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Cannot activate " + description);
    }
    private boolean clickNode(android.view.accessibility.AccessibilityNodeInfo node,String description) {
        if(node.getContentDescription()!=null && description.contentEquals(node.getContentDescription()) && node.isEnabled() && node.isClickable())
            return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
        for(int i=0;i<node.getChildCount();i++) { var child=node.getChild(i);if(child!=null && clickNode(child,description)) return true; }
        return false;
    }

    private static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    private static double luminance(int color) {
        double[] c = {(color >> 16 & 255) / 255.0, (color >> 8 & 255) / 255.0, (color & 255) / 255.0};
        for (int i = 0; i < 3; i++) c[i] = c[i] <= .04045 ? c[i] / 12.92 : Math.pow((c[i] + .055) / 1.055, 2.4);
        return .2126 * c[0] + .7152 * c[1] + .0722 * c[2];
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
