package ke.kigo.rill;

import android.app.NotificationManager;
import android.app.job.JobScheduler;
import android.content.Context;

import java.io.File;

/**
 * The Play Store build: Google Play installs updates, so there's nothing here to check, download or
 * install. It has the same methods as the website build's updater, and clears up what that one left
 * behind on phones that moved over.
 */
final class Updater {
    static final boolean BY_PLAY = true;
    static final String ACTION_UPDATE = "ke.kigo.rill.UPDATE";
    static final String UPDATES = "https://rill.kigo.ke/api/update";

    record Ready(String version, String notes) {}

    enum Outcome { UP_TO_DATE, READY, MOVED, OFFLINE, BUSY, FAILED }

    private Updater() {}

    static boolean moved(Context context) { return false; }
    static boolean automatic(Context context) { return true; }
    static void setAutomatic(Context context, boolean on) {}
    static void schedule(Context context) {}
    static boolean due(Context context) { return false; }
    static long lastChecked(Context context) { return 0; }
    static Ready ready(Context context) { return null; }
    static Outcome check(Context context) { return Outcome.UP_TO_DATE; }
    static boolean allowed(Context context) { return true; }
    static void install(Context context, Ready ready) throws java.io.IOException {}

    static void installed(Context context) { tidy(context); }

    /** Drops the website build's update job, download and notification. Does nothing after that. */
    static void tidy(Context context) {
        try {
            var old = context.getSharedPreferences("updates", Context.MODE_PRIVATE);
            if (old.getAll().isEmpty()) return;
            context.getSystemService(JobScheduler.class).cancel(41);
            context.getSystemService(NotificationManager.class).cancel(5);
            File[] files = new File(context.getCacheDir(), "updates").listFiles();
            if (files != null) for (File file : files) file.delete();
            old.edit().clear().apply();
        } catch (RuntimeException ignored) {
            // Leftovers are harmless; never fail app start over them.
        }
    }
}
