package ke.kigo.rill;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Foreground-only daily activity measurement. No account or device ID is used. */
final class AppAnalytics {
    private static final String PREFS = "rill_optional_analytics";
    // Old builds only stored consent when the user made an explicit choice.
    private static final String CONSENT = "consent";
    private static final String ACTIVITY = "daily_activity";
    private static final String PREFIX = "pending_";
    private static final String SENT_PREFIX = "sent_";
    /** Payment texts read and left unrecognised since the last event was created. Counts only, never content. */
    private static final String TEXTS_READ = "texts_read";
    private static final String TEXTS_UNRECOGNISED = "texts_unrecognised";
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
        return available(context) && activeByChoice(preferences(context));
    }

    private static boolean activeByChoice(SharedPreferences prefs) {
        return prefs.getBoolean(ACTIVITY, prefs.getBoolean(CONSENT, true));
    }

    static boolean diagnostics(Context context) {
        return enabled(context) && preferences(context).getBoolean(CONSENT, false);
    }

    static void setDiagnostics(Context context, boolean enabled) {
        if (!enabled(context)) return;
        SharedPreferences prefs = preferences(context);
        synchronized (LOCK) {
            SharedPreferences.Editor edit = prefs.edit().putBoolean(ACTIVITY, true).putBoolean(CONSENT, enabled);
            if (!enabled) {
                onBackground();
                edit.remove(TEXTS_READ).remove(TEXTS_UNRECOGNISED);
                for (String key : prefs.getAll().keySet()) {
                    if (key.startsWith(PREFIX)) {
                        // Drop queued diagnostics without re-counting a possibly delivered event.
                        edit.remove(key);
                        if (key.equals(PREFIX + DailyActiveEvent.dayNow())) edit.putBoolean(SENT_PREFIX + DailyActiveEvent.dayNow(), true);
                    }
                }
            }
            edit.apply();
        }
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
                SharedPreferences.Editor edit = prefs.edit().putBoolean(ACTIVITY, false).putBoolean(CONSENT, false);
                // Prevent a second event if consent is turned back on during this same day.
                edit.putBoolean(SENT_PREFIX + DailyActiveEvent.dayNow(), true);
                for (String key : prefs.getAll().keySet()) if (key.startsWith(PREFIX)) edit.remove(key);
                edit.remove(TEXTS_READ).remove(TEXTS_UNRECOGNISED);
                edit.apply();
            }
        } else {
            prefs.edit().putBoolean(ACTIVITY, true).apply();
            onForeground(app);
        }
    }

    /** Called only from Activity.onResume. No worker, job, receiver, or background service calls this. */
    static void onForeground(Context context) {
        Context app = context.getApplicationContext();
        if (!available(app)) return; // CI and QA builds never collect, even if opted in on an older APK.
        SharedPreferences prefs = preferences(app);
        synchronized (LOCK) {
            if (!activeByChoice(prefs)) return;
            String today = DailyActiveEvent.dayNow();
            String todayKey = PREFIX + today;
            SharedPreferences.Editor cleanup = prefs.edit();
            for (String key : prefs.getAll().keySet()) {
                if (key.startsWith(SENT_PREFIX) && !key.equals(SENT_PREFIX + today)) cleanup.remove(key);
            }
            cleanup.apply();
            if (!prefs.getBoolean(SENT_PREFIX + today, false) && !prefs.contains(todayKey)) {
                // The whole payload is built and stored once, so a retry resends exactly the same event,
                // and the text counts move into it and start again, so nothing is counted twice.
                String visitor = DailyActiveEvent.randomVisitor(new java.security.SecureRandom());
                String payload = diagnostics(app) ? DailyActiveEvent.json(today, visitor,
                        versionName(app), installAge(app),
                        prefs.getInt(TEXTS_READ, 0), prefs.getInt(TEXTS_UNRECOGNISED, 0))
                        : DailyActiveEvent.basic(today, visitor, versionName(app));
                prefs.edit().putString(todayKey, payload).remove(TEXTS_READ).remove(TEXTS_UNRECOGNISED).apply();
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

    /**
     * Counts payment texts Rill newly read into the ledger and ones from a supported sender it couldn't
     * read. Nothing is counted unless diagnostics are on; each count is capped at 10000.
     */
    static void countTexts(Context context, int read, int unrecognised) {
        if (read <= 0 && unrecognised <= 0) return;
        Context app = context.getApplicationContext();
        try {
            if (!available(app)) return;
            SharedPreferences prefs = preferences(app);
            synchronized (LOCK) {
                if (!diagnostics(app)) return;
                prefs.edit()
                        .putInt(TEXTS_READ, DailyActiveEvent.clampTexts((long) prefs.getInt(TEXTS_READ, 0) + Math.max(0, read)))
                        .putInt(TEXTS_UNRECOGNISED, DailyActiveEvent.clampTexts(
                                (long) prefs.getInt(TEXTS_UNRECOGNISED, 0) + Math.max(0, unrecognised)))
                        .apply();
            }
        } catch (RuntimeException ignored) {
            // Analytics never gets in the way of saving a payment.
        }
    }

    private static String versionName(Context app) {
        try {
            return DailyActiveEvent.version(packageInfo(app).versionName);
        } catch (Exception unknown) {
            return null;
        }
    }

    private static String installAge(Context app) {
        try {
            return DailyActiveEvent.installAgeBucket(packageInfo(app).firstInstallTime, System.currentTimeMillis());
        } catch (Exception unknown) {
            return null;
        }
    }

    private static PackageInfo packageInfo(Context app) throws Exception {
        return app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void drainPending(Context context, SharedPreferences prefs, long taskGeneration) {
        while (true) {
            String key;
            String day;
            String stored;
            byte[] requestBody;
            HttpURLConnection connection;
            synchronized (LOCK) {
                if (generation != taskGeneration || !activeByChoice(prefs)) return;
                List<String> keys = new ArrayList<>();
                for (String candidate : prefs.getAll().keySet()) if (candidate.startsWith(PREFIX)) keys.add(candidate);
                if (keys.isEmpty()) return;
                Collections.sort(keys);
                key = keys.get(0);
                day = key.substring(PREFIX.length());
                stored = prefs.getString(key, null);
                // An old bare ID still sends as a bare event; a stored payload is resent unchanged.
                String body = DailyActiveEvent.pendingBody(day, stored);
                if (body == null) {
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
                    requestBody = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    connection.setFixedLengthStreamingMode(requestBody.length);
                    active = connection;
                } catch (Exception ignored) {
                    return;
                }
            }

            try {
                OutputStream output = connection.getOutputStream();
                synchronized (LOCK) {
                    if (generation != taskGeneration || !activeByChoice(prefs) || active != connection) return;
                    try (OutputStream out = output) { out.write(requestBody); }
                }
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) return;
                synchronized (LOCK) {
                    if (generation != taskGeneration || !activeByChoice(prefs)
                            || !stored.equals(prefs.getString(key, null))) return;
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
