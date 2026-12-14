package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Optional, foreground-only daily activity measurement. No account or device ID is used. */
final class AppAnalytics {
    private static final String PREFS = "rill_optional_analytics";
    private static final String CONSENT = "consent";
    private static final String PREFIX = "pending_";
    private static final String SENT_PREFIX = "sent_";
    private static final String ENDPOINT = "https://rill.kigo.ke/api/analytics/app-active";
    private static final Object LOCK = new Object();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "rill-analytics");
        thread.setDaemon(true);
        return thread;
    });
    private static long generation;
    private static Future<?> drain;
    private static HttpURLConnection active;

    private AppAnalytics() {}

    static boolean available(Context context) {
        return context.getResources().getBoolean(R.bool.analytics_collection_enabled);
    }

    static boolean enabled(Context context) {
        return available(context) && preferences(context).getBoolean(CONSENT, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        Context app = context.getApplicationContext();
        SharedPreferences prefs = preferences(app);
        if (!available(app)) return;
        if (!enabled) {
            synchronized (LOCK) {
                generation++;
                if (active != null) active.disconnect();
                if (drain != null) drain.cancel(true);
                drain = null;
                SharedPreferences.Editor edit = prefs.edit().putBoolean(CONSENT, false);
                // Prevent a second event if consent is turned back on during this same day.
                edit.putBoolean(SENT_PREFIX + DailyActiveEvent.dayNow(), true);
                for (String key : prefs.getAll().keySet()) if (key.startsWith(PREFIX)) edit.remove(key);
                edit.apply();
            }
        } else {
            prefs.edit().putBoolean(CONSENT, true).apply();
            onForeground(app);
        }
    }

    /** Called only from Activity.onResume. No worker, job, receiver, or background service calls this. */
    static void onForeground(Context context) {
        Context app = context.getApplicationContext();
        if (!available(app)) return; // CI and QA builds never collect, even if opted in on an older APK.
        SharedPreferences prefs = preferences(app);
        synchronized (LOCK) {
            if (!prefs.getBoolean(CONSENT, false)) return;
            String today = DailyActiveEvent.dayNow();
            String todayKey = PREFIX + today;
            SharedPreferences.Editor cleanup = prefs.edit();
            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith(SENT_PREFIX) && !key.equals(SENT_PREFIX + today)) cleanup.remove(key);
            }
            cleanup.apply();
            if (!prefs.getBoolean(SENT_PREFIX + today, false) && !prefs.contains(todayKey)) {
                prefs.edit().putString(todayKey, DailyActiveEvent.randomVisitor(new java.security.SecureRandom())).apply();
            }
            if (drain == null || drain.isDone()) {
                long taskGeneration = generation;
                drain = EXECUTOR.submit(() -> drainPending(app, prefs, taskGeneration));
            }
        }
    }

    /** Stop retries when the Activity leaves foreground; the next foreground use can retry them. */
    static void onBackground() {
        synchronized (LOCK) {
            generation++;
            if (active != null) active.disconnect();
            if (drain != null) drain.cancel(true);
            drain = null;
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void drainPending(Context context, SharedPreferences prefs, long taskGeneration) {
        while (true) {
            String key;
            String day;
            String visitor;
            byte[] requestBody;
            HttpURLConnection connection;
            synchronized (LOCK) {
                if (generation != taskGeneration || !prefs.getBoolean(CONSENT, false)) return;
                List<String> keys = new ArrayList<>();
                for (String candidate : prefs.getAll().keySet()) if (candidate.startsWith(PREFIX)) keys.add(candidate);
                if (keys.isEmpty()) return;
                Collections.sort(keys);
                key = keys.get(0);
                day = key.substring(PREFIX.length());
                visitor = prefs.getString(key, null);
                if (visitor == null || !visitor.matches("[0-9a-f]{32}")) {
                    prefs.edit().remove(key).apply();
                    continue;
                }
                try {
                    connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                    connection.setRequestMethod("POST");
                    connection.setConnectTimeout(5000);
                    connection.setReadTimeout(5000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    requestBody = DailyActiveEvent.json(day, visitor).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    connection.setFixedLengthStreamingMode(requestBody.length);
                    active = connection;
                } catch (Exception ignored) {
                    return;
                }
            }

            try {
                OutputStream output = connection.getOutputStream();
                synchronized (LOCK) {
                    if (generation != taskGeneration || !prefs.getBoolean(CONSENT, false) || active != connection) return;
                    try (OutputStream out = output) { out.write(requestBody); }
                }
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) return;
                synchronized (LOCK) {
                    if (generation != taskGeneration || !prefs.getBoolean(CONSENT, false)
                            || !visitor.equals(prefs.getString(key, null))) return;
                    prefs.edit().remove(key).putBoolean(SENT_PREFIX + day, true).apply();
                    active = null;
                }
            } catch (Exception ignored) {
                return; // Offline or unavailable: retry on the next foreground visit only.
            } finally {
                synchronized (LOCK) { if (active == connection) active = null; }
                connection.disconnect();
            }
        }
    }
}
